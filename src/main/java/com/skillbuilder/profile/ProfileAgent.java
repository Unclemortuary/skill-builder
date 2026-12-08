package com.skillbuilder.profile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillbuilder.catalog.Skill;
import com.skillbuilder.catalog.SkillCatalog;
import com.skillbuilder.llm.AgentFailedException;
import com.skillbuilder.llm.AgentRunner;
import com.skillbuilder.llm.AgentRunner.ToolResult;
import com.skillbuilder.llm.ToolDefinitions;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Turns the onboarding chat into a draft of skills. It saves nothing: it asks a question, or it sends
 * the draft skills one by one and ends with a closing message.
 *
 * <p>The prompt and the tools are in src/main/resources/profile-agent. What the model says is never
 * trusted: every id is checked against the catalog, and the name and parent come from the catalog.
 */
@Component
class ProfileAgent {

    /** What the turn came to. */
    sealed interface Result {
    }

    /** The agent asks the user something. The turn has no draft items. */
    record Question(String text) implements Result {
    }

    /** The agent is finished. The skills were sent as they were confirmed, and are listed here again. */
    record Done(String text, List<DraftSkill> skills) implements Result {
    }

    /**
     * @param messages the chat so far. It ends with a user message.
     * @param file     the PDF of the chat, or null
     * @param lastTurn the agent must finish and cannot ask
     */
    record Turn(List<OnboardingMessage> messages, byte[] file, boolean lastTurn) {
    }

    private static final String ASK_QUESTION = "ask_question";
    private static final String REMINDER = "Continue: call ask_question or finish.";
    private static final String PDF_ONLY_MESSAGE = "I attached a PDF.";
    private static final int MAX_YEARS = 50;

    private record SearchInput(String query) {
    }

    private record SkillInput(@JsonProperty("skill_id") Integer skillId) {
    }

    private record AddSkillInput(@JsonProperty("skill_id") Integer skillId, String level, Integer years) {
    }

    private record QuestionInput(String text) {
    }

    private record FinishInput(String message, @JsonProperty("not_in_catalog") List<String> notInCatalog) {
    }

    private final AgentRunner runner;
    private final SkillCatalog catalog;
    private final ProfileAgentProperties properties;
    private final JsonMapper json;
    private final String systemPrompt;
    private final String lastTurnNote;
    private final List<Tool> tools;

    ProfileAgent(AgentRunner runner, SkillCatalog catalog, ProfileAgentProperties properties, JsonMapper json) {
        this.runner = runner;
        this.catalog = catalog;
        this.properties = properties;
        this.json = json;
        this.systemPrompt = resource("profile-agent/system-prompt.md");
        this.lastTurnNote = resource("profile-agent/last-turn-note.md");
        this.tools = ToolDefinitions.read(resource("profile-agent/tools.json"));
    }

    /** The time one turn may take. */
    Duration turnTimeout() {
        return runner.turnTimeout();
    }

    /**
     * Runs one turn.
     *
     * @param onSkill called with each draft skill as soon as it is confirmed against the catalog
     * @throws AgentFailedException if the agent could not finish the turn
     */
    Result run(Turn turn, Consumer<DraftSkill> onSkill) {
        TurnTools turnTools = new TurnTools(turn.lastTurn(), onSkill);
        String system = turn.lastTurn() ? systemPrompt + "\n\n" + lastTurnNote : systemPrompt;
        List<Tool> offered = tools.stream()
                .filter(tool -> !(turn.lastTurn() && tool.name().equals(ASK_QUESTION)))
                .toList();

        runner.run(new AgentRunner.Run(system, offered, conversation(turn), turnTools, REMINDER));

        return Optional.ofNullable(turnTools.result)
                .orElseThrow(() -> new AgentFailedException("The turn ended without a result."));
    }

    /** User messages that follow each other, because one got no reply, become one message. */
    private static List<MessageParam> conversation(Turn turn) {
        List<MessageParam> messages = new ArrayList<>();
        List<ContentBlockParam> userBlocks = new ArrayList<>();
        // The file comes with the first message, before its text
        if (turn.file() != null) {
            userBlocks.add(ContentBlockParam.ofDocument(document(turn.file())));
        }
        for (OnboardingMessage message : turn.messages()) {
            if (message.role() == OnboardingMessage.Role.USER) {
                if (!message.text().isEmpty()) {
                    userBlocks.add(ContentBlockParam.ofText(TextBlockParam.of(message.text())));
                }
            } else {
                messages.add(userMessage(userBlocks));
                userBlocks = new ArrayList<>();
                messages.add(MessageParam.ofAssistant(message.text()));
            }
        }
        messages.add(userMessage(userBlocks));
        return messages;
    }

    /** A message must have content. One that is only a PDF sent later has none of its own, so it gets a line. */
    private static MessageParam userMessage(List<ContentBlockParam> blocks) {
        if (blocks.isEmpty()) {
            blocks.add(ContentBlockParam.ofText(TextBlockParam.of(PDF_ONLY_MESSAGE)));
        }
        return MessageParam.ofUserOfContentBlockParams(blocks);
    }

    private static DocumentBlockParam document(byte[] pdf) {
        return DocumentBlockParam.builder()
                .source(Base64PdfSource.builder().data(Base64.getEncoder().encodeToString(pdf)).build())
                // The file is sent again in every turn, so it is cached
                .cacheControl(CacheControlEphemeral.builder().build())
                .build();
    }

    private static String resource(String path) {
        try {
            return new String(new ClassPathResource(path).getInputStream().readAllBytes(), UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** What the model's tool calls do, in one turn. */
    private final class TurnTools implements AgentRunner.ToolHandler {

        private final boolean lastTurn;
        private final Consumer<DraftSkill> onSkill;
        private final List<DraftSkill> draft = new ArrayList<>();
        private final Set<Integer> draftIds = new LinkedHashSet<>();
        private int lookups;
        private Result result;

        TurnTools(boolean lastTurn, Consumer<DraftSkill> onSkill) {
            this.lastTurn = lastTurn;
            this.onSkill = onSkill;
        }

        @Override
        public ToolResult handle(String toolName, JsonValue input) {
            try {
                return switch (toolName) {
                    case "search_skills" -> searchSkills(input.convert(SearchInput.class));
                    case "get_skill" -> getSkill(input.convert(SkillInput.class));
                    case "add_skill" -> addSkill(input.convert(AddSkillInput.class));
                    case ASK_QUESTION -> askQuestion(input.convert(QuestionInput.class));
                    case "finish" -> finish(input.convert(FinishInput.class));
                    default -> ToolResult.error("There is no tool called " + toolName + ".");
                };
            } catch (IllegalArgumentException | AnthropicException e) {
                return ToolResult.error("The input of " + toolName + " is not valid.");
            }
        }

        private ToolResult searchSkills(SearchInput input) {
            countLookup();
            return ToolResult.ok(json.writeValueAsString(
                    catalog.search(input.query() == null ? "" : input.query()).stream().map(TurnTools::lookup).toList()));
        }

        private ToolResult getSkill(SkillInput input) {
            countLookup();
            return input.skillId() == null ? ToolResult.error("skill_id is missing.")
                    : catalog.find(input.skillId())
                            .map(skill -> ToolResult.ok(json.writeValueAsString(lookup(skill))))
                            .orElseGet(() -> ToolResult.error("The catalog has no skill with id " + input.skillId() + "."));
        }

        private void countLookup() {
            if (++lookups > properties.maxLookupsPerTurn()) {
                throw new AgentFailedException("The agent made more than " + properties.maxLookupsPerTurn()
                        + " catalog lookups in one turn.");
            }
        }

        private ToolResult addSkill(AddSkillInput input) {
            Optional<Skill> skill = input.skillId() == null ? Optional.empty() : catalog.find(input.skillId());
            if (skill.isEmpty()) {
                return ToolResult.error("The catalog has no skill with id " + input.skillId()
                        + ". Search the catalog for the id.");
            }
            UserSkill.Level level = level(input.level());
            if (level == null) {
                return ToolResult.error("level must be BASIC, INTERMEDIATE, ADVANCED or EXPERT.");
            }
            if (input.years() == null || input.years() < 0 || input.years() > MAX_YEARS) {
                return ToolResult.error("years must be a whole number from 0 to " + MAX_YEARS + ".");
            }
            if (!draftIds.add(skill.get().id())) {
                return ToolResult.error(skill.get().name() + " is in the draft already.");
            }
            DraftSkill added = new DraftSkill(skill.get().id(), skill.get().name(), skill.get().parentId(), level,
                    input.years());
            draft.add(added);
            onSkill.accept(added);
            return ToolResult.ok(skill.get().name() + " is in the draft.");
        }

        private ToolResult askQuestion(QuestionInput input) {
            if (lastTurn) {
                return ToolResult.error("This is the last turn, so you cannot ask. Call finish.");
            }
            if (!draft.isEmpty()) {
                return ToolResult.error("The draft has started, so you cannot ask a question now. Call finish.");
            }
            if (input.text() == null || input.text().isBlank()) {
                return ToolResult.error("text is empty.");
            }
            result = new Question(input.text().strip());
            return ToolResult.endTurn();
        }

        private ToolResult finish(FinishInput input) {
            if (input.message() == null || input.message().isBlank()) {
                return ToolResult.error("message is empty.");
            }
            result = new Done(closingMessage(input.message().strip(), input.notInCatalog()), List.copyOf(draft));
            return ToolResult.endTurn();
        }

        private static SkillLookup lookup(Skill skill) {
            return new SkillLookup(skill.id(), skill.name(), skill.parentId());
        }
    }

    private record SkillLookup(int id, String name, Integer parentId) {
    }

    private static UserSkill.Level level(String name) {
        for (UserSkill.Level level : UserSkill.Level.values()) {
            if (level.name().equals(name)) {
                return level;
            }
        }
        return null;
    }

    /** The agent's message, then the note about the skills the catalog does not have. */
    private static String closingMessage(String message, List<String> notInCatalog) {
        List<String> names = notInCatalog == null ? List.of() : notInCatalog.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
        if (names.isEmpty()) {
            return message;
        }
        return message + " " + names.stream().collect(Collectors.joining(", "))
                + (names.size() == 1 ? " is" : " are") + " not in our catalog at the moment.";
    }
}
