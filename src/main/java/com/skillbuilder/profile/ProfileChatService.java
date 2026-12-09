package com.skillbuilder.profile;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skillbuilder.llm.AgentFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The onboarding chat: who may send a message, what is stored, and what each turn came to. A turn
 * calls the agent, which can take long, so no database transaction is open while it runs.
 */
@Service
class ProfileChatService {

    /** A message and at most one PDF. */
    record Attachment(String name, byte[] content) {
    }

    /** What the client reads on a page load. */
    record ChatView(String status, @JsonInclude(JsonInclude.Include.NON_NULL) String fileName,
            List<ChatMessage> messages) {
    }

    /** How a turn ended. Skills were passed on as they came. */
    sealed interface Outcome {
    }

    record Asked(String text) implements Outcome {
    }

    record Finished(String text) implements Outcome {
    }

    record Stopped(String detail) implements Outcome {
    }

    /** A turn that may start. It holds the account's turn until it is closed. */
    static final class StartedTurn implements AutoCloseable {

        private final UUID accountId;
        private final boolean lastTurn;
        private final Runnable release;
        private boolean closed;

        private StartedTurn(UUID accountId, boolean lastTurn, Runnable release) {
            this.accountId = accountId;
            this.lastTurn = lastTurn;
            this.release = release;
        }

        @Override
        public synchronized void close() {
            if (!closed) {
                closed = true;
                release.run();
            }
        }
    }

    static final int MAX_USER_MESSAGES = 10;
    static final int MAX_TEXT_LENGTH = 10_000;
    static final int MAX_FILE_BYTES = 10 * 1024 * 1024;
    static final int MAX_PAGES = 20;
    private static final String UNAVAILABLE = "The assistant stopped.";
    private static final Logger LOG = LoggerFactory.getLogger(ProfileChatService.class);

    private final OnboardingChatRepository chats;
    private final OnboardingMessageRepository messages;
    private final ProfileService profile;
    private final ProfileAgent agent;
    private final ProfileAgentProperties properties;
    private final TransactionTemplate transaction;
    private final JsonMapper json;
    private final Clock clock;
    /** Accounts with a turn in progress. The app runs as one instance. */
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();

    ProfileChatService(OnboardingChatRepository chats, OnboardingMessageRepository messages, ProfileService profile,
            ProfileAgent agent, ProfileAgentProperties properties, TransactionTemplate transaction, JsonMapper json,
            Clock clock) {
        this.chats = chats;
        this.messages = messages;
        this.profile = profile;
        this.agent = agent;
        this.properties = properties;
        this.transaction = transaction;
        this.json = json;
        this.clock = clock;
    }

    ChatView view(UUID accountId) {
        Optional<OnboardingChat> chat = chats.find(accountId);
        if (chat.isEmpty()) {
            return new ChatView("NONE", null, List.of());
        }
        List<ChatMessage> history = messages.findByAccountId(accountId).stream()
                .map(message -> new ChatMessage(message.role(), message.text(), draft(message.skills())))
                .toList();
        return new ChatView(chat.get().status().name(), chat.get().fileName(), history);
    }

    /**
     * Checks the message and stores it, with its file. The agent is not called yet.
     *
     * @param text the text of the message, or null
     * @param file the PDF, or null
     * @throws ChatRejectedException if the message cannot be accepted. The message and the file are not
     *                               stored then. The one thing that can change is that a chat which has
     *                               started is marked as failed when the daily limit is reached.
     */
    StartedTurn begin(UUID accountId, String text, Attachment file) {
        if (!running.add(accountId)) {
            throw new ChatRejectedException(ChatRejectedException.Reason.TURN_RUNNING);
        }
        try {
            return new StartedTurn(accountId, store(accountId, text, file), () -> running.remove(accountId));
        } catch (RuntimeException e) {
            running.remove(accountId);
            throw e;
        }
    }

    /**
     * Runs the agent for a started turn, stores what it said, and closes the turn.
     *
     * @param onSkill called with each draft skill as the agent confirms it. It may throw
     *                {@link TurnCancelledException}, which ends the turn without a reply.
     */
    Outcome run(StartedTurn turn, Consumer<DraftSkill> onSkill) {
        UUID accountId = turn.accountId;
        try {
            ProfileAgent.Turn input = new ProfileAgent.Turn(messages.findByAccountId(accountId),
                    chats.findFile(accountId).map(OnboardingChatRepository.StoredFile::fileContent).orElse(null),
                    turn.lastTurn);
            return switch (agent.run(input, onSkill)) {
                case ProfileAgent.Question question -> {
                    messages.insert(accountId, OnboardingMessage.Role.AGENT, question.text(), null);
                    yield new Asked(question.text());
                }
                case ProfileAgent.Done done -> {
                    saveClosingMessage(accountId, done);
                    yield new Finished(done.text());
                }
            };
        } catch (TurnCancelledException e) {
            throw e;
        } catch (AgentFailedException e) {
            if (Thread.currentThread().isInterrupted()) {
                // The runner restores the flag when the client left and the turn was stopped
                throw new TurnCancelledException(e);
            }
            LOG.warn("The profile agent failed: {}", e.getMessage());
            return fail(accountId);
        } catch (RuntimeException e) {
            LOG.error("The onboarding turn broke", e);
            return fail(accountId);
        } finally {
            // After a failure is stored: a message that came in between would find an open chat
            turn.close();
        }
    }

    /** The time one turn may take. */
    Duration turnTimeout() {
        return agent.turnTimeout();
    }

    private Outcome fail(UUID accountId) {
        chats.finish(accountId, OnboardingChat.Status.FAILED);
        return new Stopped(UNAVAILABLE);
    }

    private void saveClosingMessage(UUID accountId, ProfileAgent.Done done) {
        transaction.executeWithoutResult(status -> {
            messages.insert(accountId, OnboardingMessage.Role.AGENT, done.text(), json.writeValueAsString(done.skills()));
            chats.finish(accountId, OnboardingChat.Status.DONE);
        });
    }

    /** True if this is the last turn the chat allows. */
    private boolean store(UUID accountId, String text, Attachment file) {
        if (!profile.skillIds(accountId).isEmpty()) {
            throw new ChatRejectedException(ChatRejectedException.Reason.PROFILE_HAS_SKILLS);
        }
        Optional<OnboardingChat> chat = chats.find(accountId);
        int userMessages = chat.isPresent() ? messages.countUserMessages(accountId) : 0;
        boolean finished = chat.isPresent() && chat.get().status() != OnboardingChat.Status.OPEN;
        if (finished || userMessages >= MAX_USER_MESSAGES) {
            throw new ChatRejectedException(ChatRejectedException.Reason.CHAT_FINISHED);
        }

        String message = text == null ? "" : text.strip();
        if (message.isEmpty() && file == null) {
            throw new ChatRejectedException(ChatRejectedException.Reason.NO_MESSAGE);
        }
        if (message.codePointCount(0, message.length()) > MAX_TEXT_LENGTH) {
            throw new ChatRejectedException(ChatRejectedException.Reason.TEXT_TOO_LONG);
        }
        int pages = file == null ? 0 : checkFile(file, chat.map(OnboardingChat::fileName).orElse(null));

        if (messages.countUserMessagesSince(startOfToday()) >= properties.dailyTurnLimit()) {
            // The client treats this as the assistant failing, so a chat that has started is over
            if (chat.isPresent()) {
                chats.finish(accountId, OnboardingChat.Status.FAILED);
            }
            throw new ChatRejectedException(ChatRejectedException.Reason.DAILY_LIMIT_REACHED);
        }

        transaction.executeWithoutResult(status -> {
            if (chat.isEmpty()) {
                chats.insert(accountId, file == null ? null : file.name(), file == null ? null : file.content(),
                        file == null ? null : pages);
            } else if (file != null) {
                chats.attachFile(accountId, file.name(), file.content(), pages);
            }
            messages.insert(accountId, OnboardingMessage.Role.USER, message, null);
        });
        return userMessages + 1 >= MAX_USER_MESSAGES;
    }

    /** The number of pages of the file. */
    private static int checkFile(Attachment file, String fileOfChat) {
        if (fileOfChat != null || file.content().length > MAX_FILE_BYTES) {
            throw new ChatRejectedException(fileOfChat != null
                    ? ChatRejectedException.Reason.SECOND_FILE
                    : ChatRejectedException.Reason.FILE_TOO_LARGE);
        }
        int pages = PdfInspector.pageCount(file.content())
                .orElseThrow(() -> new ChatRejectedException(ChatRejectedException.Reason.NOT_A_PDF));
        if (pages > MAX_PAGES) {
            throw new ChatRejectedException(ChatRejectedException.Reason.TOO_MANY_PAGES);
        }
        return pages;
    }

    private OffsetDateTime startOfToday() {
        return LocalDate.now(clock).atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private List<DraftSkill> draft(String skillsJson) {
        return skillsJson == null ? null : json.readValue(skillsJson, new TypeReference<List<DraftSkill>>() {
        });
    }
}
