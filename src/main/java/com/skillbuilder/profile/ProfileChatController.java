package com.skillbuilder.profile;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The onboarding chat of the signed-in user. SecurityConfig requires a session for every /api path.
 *
 * <p>A message is answered with a stream of server-sent events: one turn of the agent. Problems found
 * before the stream starts are normal error responses. The agent runs on a thread of its own, and
 * the events are sent from there as the agent produces them.
 */
@RestController
class ProfileChatController {

    private static final String CHAT_PATH = "/api/profile/chat";
    /** On top of the time limit of a turn, so that the stream is never cut short by the server. */
    private static final Duration STREAM_TIMEOUT_MARGIN = Duration.ofSeconds(30);
    /**
     * A write is the only way to find out that the client has gone, and a model call can take long
     * without producing one. So a comment goes out now and then.
     */
    private static final Duration KEEP_ALIVE = Duration.ofSeconds(5);
    private static final Logger LOG = LoggerFactory.getLogger(ProfileChatController.class);

    private final ProfileChatService chat;
    private final long streamTimeoutMillis;

    ProfileChatController(ProfileChatService chat) {
        this.chat = chat;
        this.streamTimeoutMillis = chat.turnTimeout().plus(STREAM_TIMEOUT_MARGIN).toMillis();
    }

    @GetMapping(CHAT_PATH)
    ProfileChatService.ChatView chat(@AuthenticationPrincipal Jwt jwt) {
        return chat.view(accountId(jwt));
    }

    @PostMapping(CHAT_PATH)
    SseEmitter send(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String text,
            @RequestParam(required = false) MultipartFile file) throws IOException {
        ProfileChatService.Attachment attachment = file == null || file.isEmpty() ? null
                : new ProfileChatService.Attachment(fileName(file), file.getBytes());
        ProfileChatService.StartedTurn turn = chat.begin(accountId(jwt), text, attachment);

        SseEmitter emitter = new SseEmitter(streamTimeoutMillis);
        Thread worker = Thread.ofVirtual().unstarted(() -> stream(turn, emitter));
        // When the client is gone, the turn stops
        emitter.onCompletion(worker::interrupt);
        emitter.onTimeout(worker::interrupt);
        emitter.onError(error -> worker.interrupt());
        worker.start();
        Thread.ofVirtual().start(() -> keepAlive(emitter, worker));
        return emitter;
    }

    @ExceptionHandler
    ErrorResponse refused(ChatRejectedException rejected) {
        return switch (rejected.reason()) {
            case PROFILE_HAS_SKILLS -> problem(rejected, HttpStatus.CONFLICT, "The profile has skills already.");
            case CHAT_FINISHED -> problem(rejected, HttpStatus.CONFLICT, "The chat is finished.");
            case TURN_RUNNING -> problem(rejected, HttpStatus.TOO_MANY_REQUESTS, "A turn is running already.");
            case DAILY_LIMIT_REACHED -> problem(rejected, HttpStatus.TOO_MANY_REQUESTS,
                    "The assistant has reached its limit for today.");
            case NO_MESSAGE -> problem(rejected, HttpStatus.BAD_REQUEST, "Write a message or attach a PDF.");
            case TEXT_TOO_LONG -> problem(rejected, HttpStatus.BAD_REQUEST,
                    "The message is longer than " + ProfileChatService.MAX_TEXT_LENGTH + " characters.");
            case FILE_TOO_LARGE -> problem(rejected, HttpStatus.CONTENT_TOO_LARGE, "The file is over 10 MB.");
            case TOO_MANY_PAGES -> problem(rejected, HttpStatus.CONTENT_TOO_LARGE,
                    "The file has more than " + ProfileChatService.MAX_PAGES + " pages.");
            case SECOND_FILE -> problem(rejected, HttpStatus.CONTENT_TOO_LARGE, "The chat has a file already.");
            case NOT_A_PDF -> problem(rejected, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The file is not a readable PDF.");
        };
    }

    private void stream(ProfileChatService.StartedTurn turn, SseEmitter emitter) {
        try {
            ProfileChatService.Outcome outcome = chat.run(turn, skill -> send(emitter, "skill", skill));
            switch (outcome) {
                case ProfileChatService.Asked asked -> send(emitter, "question", Map.of("text", asked.text()));
                case ProfileChatService.Finished finished -> send(emitter, "done", Map.of("text", finished.text()));
                case ProfileChatService.Stopped stopped -> send(emitter, "unavailable",
                        Map.of("detail", stopped.detail()));
            }
            emitter.complete();
        } catch (TurnCancelledException e) {
            LOG.info("The client left during a turn, so the turn stopped.");
        } catch (RuntimeException e) {
            LOG.error("Could not stream a turn", e);
            emitter.completeWithError(e);
        }
    }

    /** Until the turn ends. If the client is gone, stops the turn. */
    private static void keepAlive(SseEmitter emitter, Thread worker) {
        try {
            while (worker.isAlive()) {
                Thread.sleep(KEEP_ALIVE);
                emitter.send(SseEmitter.event().comment("keep-alive"));
            }
        } catch (IOException | IllegalStateException e) {
            worker.interrupt();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            throw new TurnCancelledException(e);
        }
    }

    private static ErrorResponse problem(ChatRejectedException rejected, HttpStatus status, String detail) {
        // The reason tells apart the answers that share a status, such as the two kinds of 429
        return ErrorResponse.builder(rejected, status, detail).property("reason", rejected.reason().name()).build();
    }

    private static String fileName(MultipartFile file) {
        String name = StringUtils.getFilename(file.getOriginalFilename());
        return StringUtils.hasText(name) ? name : "file.pdf";
    }

    private static UUID accountId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
