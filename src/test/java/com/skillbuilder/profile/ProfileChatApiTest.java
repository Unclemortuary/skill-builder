package com.skillbuilder.profile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.spec.SecretKeySpec;

import com.skillbuilder.llm.FakeAnthropic;
import com.skillbuilder.llm.FakeAnthropic.Reply;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The /api/profile/chat endpoints, with the Anthropic API stood in for by {@link FakeAnthropic}. Every test
 * has its own account, so none sees another one's data.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class ProfileChatApiTest {

    private static final String CHAT = "/api/profile/chat";
    private static final int JAVA = 56;
    private static final int SPRING_BOOT = 80;
    private static final int POSTGRESQL = 14;
    private static final int NEXT_JS = 113;
    private static final int NODE_JS = 33;
    private static final int MAX_LOOKUPS = 3;
    private static final byte[] KEY = randomKey();
    private static final FakeAnthropic ANTHROPIC = new FakeAnthropic();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("skillbuilder.jwt-key", () -> Base64.getEncoder().encodeToString(KEY));
        registry.add("skillbuilder.llm.api-key", () -> "test-key");
        registry.add("skillbuilder.llm.base-url", ANTHROPIC::baseUrl);
        registry.add("skillbuilder.profile-agent.max-lookups-per-turn", () -> MAX_LOOKUPS);
    }

    @BeforeEach
    void forgetEarlierRequests() {
        ANTHROPIC.forget();
    }

    @AfterAll
    static void stopFake() {
        ANTHROPIC.close();
    }

    // ---- The chat before and after turns

    @Test
    void aChatThatHasNotStartedIsNone() throws Exception {
        HttpResponse<String> response = newUser().getChat();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).isEqualTo(json("{\"status\":\"NONE\",\"messages\":[]}"));
    }

    @Test
    void aQuestionTurnSendsOnlyAQuestion() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years of Java?"));

        HttpResponse<String> response = user.send("I write Java and use PostgreSQL.");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("text/event-stream");
        assertThat(eventNames(response)).containsExactly("question");
        assertThat(events(response).getFirst().data().path("text").asString()).isEqualTo("How many years of Java?");
        assertThat(user.skillCount()).isZero();
    }

    @Test
    void theChatIsStoredSoThatAReloadShowsItAgain() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years of Java?"));
        user.send("I write Java.");

        JsonNode chat = json(user.getChat());

        assertThat(chat.path("status").asString()).isEqualTo("OPEN");
        assertThat(chat.has("fileName")).isFalse();
        assertThat(chat.path("messages")).hasSize(2);
        assertThat(chat.path("messages").get(0).path("role").asString()).isEqualTo("USER");
        assertThat(chat.path("messages").get(0).path("text").asString()).isEqualTo("I write Java.");
        assertThat(chat.path("messages").get(1).path("role").asString()).isEqualTo("AGENT");
        assertThat(chat.path("messages").get(1).path("text").asString()).isEqualTo("How many years of Java?");
        assertThat(chat.path("messages").get(1).has("skills")).isFalse();
    }

    @Test
    void theNextTurnSendsTheWholeConversationToTheAgent() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years of Java?"));
        user.send("I write Java.");

        user.send("Eight years.");

        JsonNode messages = ANTHROPIC.requests().get(1).path("messages");
        assertThat(messages).hasSize(3);
        assertThat(messages.get(0).path("role").asString()).isEqualTo("user");
        assertThat(messages.get(0).toString()).contains("I write Java.");
        assertThat(messages.get(1).path("role").asString()).isEqualTo("assistant");
        assertThat(messages.get(1).toString()).contains("How many years of Java?");
        assertThat(messages.get(2).path("role").asString()).isEqualTo("user");
        assertThat(messages.get(2).toString()).contains("Eight years.");
    }

    @Test
    void aMessageThatGotNoReplyIsSentTogetherWithTheNextOne() throws Exception {
        User user = newUser();
        user.startChat();
        user.addMessage("USER", "I write Java.");
        ANTHROPIC.answerInOrder(ask("How many years?"));

        user.send("And PostgreSQL.");

        JsonNode messages = ANTHROPIC.requests().getFirst().path("messages");
        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).toString()).contains("I write Java.").contains("And PostgreSQL.");
    }

    // ---- The finishing turn

    @Test
    void theFinishingTurnSendsCatalogSkillsOneByOneAndEndsWithDone() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(
                Reply.toolUse("search_skills", Map.of("query", "Java")),
                addSkill(JAVA, "ADVANCED", 8),
                addSkill(POSTGRESQL, "INTERMEDIATE", 3),
                finish("Here is your draft.", List.of()));

        HttpResponse<String> response = user.send("Java for 8 years, PostgreSQL for 3.");

        assertThat(eventNames(response)).containsExactly("skill", "skill", "done");
        List<Event> events = events(response);
        assertThat(events.get(0).data()).isEqualTo(json(
                "{\"skillId\":56,\"name\":\"Java\",\"parentId\":null,\"level\":\"ADVANCED\",\"years\":8}"));
        assertThat(events.get(1).data()).isEqualTo(json(
                "{\"skillId\":14,\"name\":\"PostgreSQL\",\"parentId\":92,\"level\":\"INTERMEDIATE\",\"years\":3}"));
        assertThat(events.get(2).data().path("text").asString()).isEqualTo("Here is your draft.");
        // The agent saw what the catalog lookup found
        JsonNode lookup = ANTHROPIC.requests().get(1).path("messages").get(2).path("content").get(0);
        assertThat(lookup.path("content").asString()).contains("\"id\":56").contains("\"name\":\"Java\"");
    }

    @Test
    void skillsTheCatalogDoesNotHaveAreNamedInTheClosingMessageOnly() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(JAVA, "BASIC", 1), finish("Done.", List.of("Rust")));

        HttpResponse<String> response = user.send("Java and Rust.");

        assertThat(eventNames(response)).containsExactly("skill", "done");
        assertThat(events(response).get(1).data().path("text").asString())
                .isEqualTo("Done. Rust is not in our catalog at the moment.");
    }

    @Test
    void severalSkillsTheCatalogDoesNotHaveAreListed() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(finish("Done.", List.of("Rust", "Elixir")));

        HttpResponse<String> response = user.send("Rust and Elixir.");

        assertThat(eventNames(response)).containsExactly("done");
        assertThat(events(response).getFirst().data().path("text").asString())
                .isEqualTo("Done. Rust, Elixir are not in our catalog at the moment.");
    }

    @Test
    void anIdThatIsNotInTheCatalogIsDroppedAndTheAgentIsTold() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(9999, "BASIC", 1), finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Something.");

        assertThat(eventNames(response)).containsExactly("done");
        JsonNode result = ANTHROPIC.requests().get(1).path("messages").get(2).path("content").get(0);
        assertThat(result.path("is_error").asBoolean()).isTrue();
    }

    @Test
    void aSkillIsSentOnlyOnce() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(JAVA, "BASIC", 1), addSkill(JAVA, "EXPERT", 9), finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Java in the text and in the PDF.");

        assertThat(eventNames(response)).containsExactly("skill", "done");
        assertThat(events(response).getFirst().data().path("level").asString()).isEqualTo("BASIC");
    }

    @Test
    void aLevelOrYearsOutOfRangeDropTheSkill() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(
                addSkill(JAVA, "GURU", 1), addSkill(JAVA, "BASIC", 51), addSkill(JAVA, "BASIC", -1),
                finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Java.");

        assertThat(eventNames(response)).containsExactly("done");
    }

    @Test
    void ancestorsAreNotAdded() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(NEXT_JS, "INTERMEDIATE", 2), finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Next.js for 2 years.");

        assertThat(events(response)).extracting(Event::name).containsExactly("skill", "done");
        assertThat(events(response).getFirst().data().path("skillId").asInt()).isEqualTo(NEXT_JS);
        assertThat(events(response).getFirst().data().path("parentId").asInt()).isEqualTo(NODE_JS);
    }

    @Test
    void aTurnCannotAskAfterItHasStartedTheDraft() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(JAVA, "BASIC", 1), ask("One more thing?"), finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Java.");

        assertThat(eventNames(response)).containsExactly("skill", "done");
    }

    @Test
    void theDraftIsStoredWithTheClosingMessageAndTheChatIsFinished() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(SPRING_BOOT, "ADVANCED", 4), finish("Done.", List.of()));
        user.send("Spring Boot for 4 years.");

        JsonNode chat = json(user.getChat());

        assertThat(chat.path("status").asString()).isEqualTo("DONE");
        JsonNode closing = chat.path("messages").get(1);
        assertThat(closing.path("role").asString()).isEqualTo("AGENT");
        assertThat(closing.path("text").asString()).isEqualTo("Done.");
        assertThat(closing.path("skills")).isEqualTo(json(
                "[{\"skillId\":80,\"name\":\"Spring Boot\",\"parentId\":56,\"level\":\"ADVANCED\",\"years\":4}]"));
    }

    @Test
    void noTurnChangesTheProfile() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(JAVA, "BASIC", 1), finish("Done.", List.of()));

        user.send("Java.");

        assertThat(user.skillCount()).isZero();
    }

    @Test
    void theTurnWithTheTenthUserMessageEndsWithDoneNotAQuestion() throws Exception {
        User user = newUser();
        user.startChat();
        for (int i = 1; i <= 9; i++) {
            user.addMessage("USER", "Message " + i);
            user.addMessage("AGENT", "Question " + i);
        }
        // The model tries to ask anyway, and then finishes
        ANTHROPIC.answerInOrder(ask("Once more?"), finish("Done.", List.of()));

        HttpResponse<String> response = user.send("Message 10");

        assertThat(eventNames(response)).containsExactly("done");
        assertThat(toolNames(ANTHROPIC.requests().getFirst())).doesNotContain("ask_question").contains("finish");
    }

    @Test
    void theTurnBeforeTheTenthStillOffersQuestions() throws Exception {
        User user = newUser();
        user.startChat();
        for (int i = 1; i <= 8; i++) {
            user.addMessage("USER", "Message " + i);
            user.addMessage("AGENT", "Question " + i);
        }
        ANTHROPIC.answerInOrder(ask("Question 9"));

        user.send("Message 9");

        assertThat(toolNames(ANTHROPIC.requests().getFirst())).contains("ask_question");
    }

    @Test
    void anUnansweredTenthMessageLeavesNoRoomForAnother() throws Exception {
        User user = newUser();
        user.startChat();
        for (int i = 1; i <= 10; i++) {
            user.addMessage("USER", "Message " + i);
        }

        assertThat(user.send("Message 11").statusCode()).isEqualTo(409);
        assertThat(ANTHROPIC.requests()).isEmpty();
    }

    @Test
    void theAgentCanLookUpOnlyAFewTimesPerTurn() throws Exception {
        User user = newUser();
        ANTHROPIC.answerWith(request -> Reply.toolUse("search_skills", Map.of("query", "Java")));

        HttpResponse<String> response = user.send("Java.");

        assertThat(eventNames(response)).containsExactly("unavailable");
        assertThat(ANTHROPIC.requests()).hasSize(MAX_LOOKUPS + 1);
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("FAILED");
    }

    // ---- The agent fails

    @Test
    void aFailingAgentIsRetriedThenUnavailableIsSentAndTheChatFails() throws Exception {
        User user = newUser();
        ANTHROPIC.answerWith(request -> Reply.error(500));

        HttpResponse<String> response = user.send("Java.");

        assertThat(eventNames(response)).containsExactly("unavailable");
        assertThat(events(response).getFirst().data().path("detail").asString()).isNotBlank();
        // The call and two retries
        assertThat(ANTHROPIC.requests()).hasSize(3);
        JsonNode chat = json(user.getChat());
        assertThat(chat.path("status").asString()).isEqualTo("FAILED");
        assertThat(chat.path("messages")).hasSize(1);
        assertThat(chat.path("messages").get(0).path("text").asString()).isEqualTo("Java.");
        assertThat(user.skillCount()).isZero();
    }

    @Test
    void skillsSentBeforeTheFailureStayValid() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(addSkill(JAVA, "BASIC", 1), Reply.error(500));

        HttpResponse<String> response = user.send("Java.");

        assertThat(eventNames(response)).containsExactly("skill", "unavailable");
    }

    @Test
    void aRefusalIsAFailure() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(Reply.stopped("refusal"));

        assertThat(eventNames(user.send("Java."))).containsExactly("unavailable");
    }

    @Test
    void aFailedChatIsFinished() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(Reply.stopped("refusal"));
        user.send("Java.");
        ANTHROPIC.forget();

        assertThat(user.send("Again.").statusCode()).isEqualTo(409);
        assertThat(ANTHROPIC.requests()).isEmpty();
    }

    // ---- Refused before the stream starts

    @Test
    void aProfileWithSkillsGetsNoAgent() throws Exception {
        User user = newUser();
        user.addSkill(JAVA);

        HttpResponse<String> response = user.send("Java.");

        assertThat(response.statusCode()).isEqualTo(409);
        assertProblem(response);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void aFinishedChatTakesNoMoreMessages() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(finish("Done.", List.of()));
        user.send("Nothing.");
        ANTHROPIC.forget();

        HttpResponse<String> response = user.send("More.");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("messages")).hasSize(2);
    }

    @Test
    void emptyTextWithoutAFileIsRefused() throws Exception {
        User user = newUser();

        assertThat(user.send("").statusCode()).isEqualTo(400);
        assertThat(user.send("   ").statusCode()).isEqualTo(400);
        assertThat(user.send(null).statusCode()).isEqualTo(400);
        assertProblem(user.send(""));
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void textOver10000CharactersIsRefusedAndExactly10000IsNot() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("Which?"));

        assertThat(user.send("a".repeat(10_001)).statusCode()).isEqualTo(400);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(user.send("a".repeat(10_000)).statusCode()).isEqualTo(200);
    }

    @Test
    void aSecondTurnWhileOneRunsIsRefused() throws Exception {
        User user = newUser();
        CountDownLatch turnStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ANTHROPIC.answerWith(request -> {
            turnStarted.countDown();
            await(release);
            return ask("Which?");
        });
        CompletableFuture<HttpResponse<String>> first = CompletableFuture.supplyAsync(() -> user.send("Java."));
        assertThat(turnStarted.await(10, TimeUnit.SECONDS)).isTrue();

        HttpResponse<String> second = user.send("Java again.");
        release.countDown();

        assertThat(second.statusCode()).isEqualTo(429);
        assertProblem(second);
        assertThat(json(second).path("reason").asString()).isEqualTo("TURN_RUNNING");
        assertThat(eventNames(first.get(10, TimeUnit.SECONDS))).containsExactly("question");
        assertThat(json(user.getChat()).path("messages")).hasSize(2);
    }

    @Test
    void aTurnStopsWhenTheClientLeavesAndItsMessageIsSentWithTheNextOne() throws Exception {
        User user = newUser();
        CountDownLatch turnStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        ANTHROPIC.answerWith(request -> {
            if (requests.getAndIncrement() == 0) {
                turnStarted.countDown();
                await(release);
            }
            return ask("Which?");
        });

        try (Socket socket = user.sendAndLeave("Java.")) {
            assertThat(turnStarted.await(10, TimeUnit.SECONDS)).isTrue();
        }

        // The server finds out at its next write, which is a few seconds away
        HttpResponse<String> next = user.send("Again.");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (next.statusCode() == 429 && System.nanoTime() < deadline) {
            Thread.sleep(500);
            next = user.send("Again.");
        }
        release.countDown();

        assertThat(next.statusCode()).isEqualTo(200);
        assertThat(json(user.getChat()).path("messages")).extracting(message -> message.path("role").asString())
                .containsExactly("USER", "USER", "AGENT");
        assertThat(ANTHROPIC.requests().get(1).path("messages").get(0).toString())
                .contains("Java.").contains("Again.");
    }

    @Test
    void aNewTurnIsPossibleAfterTheLastOneEnded() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("Which?"));

        assertThat(user.send("Java.").statusCode()).isEqualTo(200);
        assertThat(user.send("Java 8.").statusCode()).isEqualTo(200);
    }

    // ---- The attachment

    @Test
    void aPdfIsSentToTheAgentBeforeTheText() throws Exception {
        User user = newUser();
        byte[] pdf = TestPdfs.withPages(2);
        ANTHROPIC.answerInOrder(ask("How many years?"));

        HttpResponse<String> response = user.send("My CV.", "cv.pdf", pdf);

        assertThat(eventNames(response)).containsExactly("question");
        JsonNode content = ANTHROPIC.requests().getFirst().path("messages").get(0).path("content");
        assertThat(content.get(0).path("type").asString()).isEqualTo("document");
        assertThat(content.get(0).path("source").path("media_type").asString()).isEqualTo("application/pdf");
        assertThat(Base64.getDecoder().decode(content.get(0).path("source").path("data").asString()))
                .isEqualTo(pdf);
        assertThat(content.get(1).path("text").asString()).isEqualTo("My CV.");
    }

    @Test
    void aPdfAloneIsAMessage() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years?"));

        HttpResponse<String> response = user.send(null, "cv.pdf", TestPdfs.withPages(1));

        assertThat(eventNames(response)).containsExactly("question");
        assertThat(json(user.getChat()).path("messages").get(0).path("text").asString()).isEmpty();
    }

    @Test
    void thePdfIsStoredWithTheChatAndSentAgainInTheNextTurn() throws Exception {
        User user = newUser();
        byte[] pdf = TestPdfs.withPages(3);
        ANTHROPIC.answerInOrder(ask("How many years?"));
        user.send("My CV.", "cv.pdf", pdf);

        user.send("Eight.");

        Map<String, Object> stored = jdbc.sql("select file_name, file_content, file_pages from onboarding_chats "
                + "where account_id = ?").param(user.id).query().singleRow();
        assertThat(stored.get("file_name")).isEqualTo("cv.pdf");
        assertThat((byte[]) stored.get("file_content")).isEqualTo(pdf);
        assertThat(stored.get("file_pages")).isEqualTo(3);
        assertThat(json(user.getChat()).path("fileName").asString()).isEqualTo("cv.pdf");
        assertThat(ANTHROPIC.requests().get(1).path("messages").get(0).path("content").get(0).path("type")
                .asString()).isEqualTo("document");
    }

    @Test
    void aPdfAttachedLaterWithoutTextIsAMessageToo() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years of Java?"), ask("Anything else?"));
        user.send("I am a Java developer.");

        HttpResponse<String> response = user.send(null, "cv.pdf", TestPdfs.withPages(1));

        assertThat(eventNames(response)).containsExactly("question");
        JsonNode last = ANTHROPIC.requests().get(1).path("messages").get(2);
        assertThat(last.path("role").asString()).isEqualTo("user");
        assertThat(last.path("content")).isNotEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("OPEN");
    }

    @Test
    void aFileIsAPdfByItsContentNotByItsName() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("How many years?"));

        HttpResponse<String> response = user.send("My CV.", "notes.txt", TestPdfs.withPages(1), "text/plain");

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void aFileThatIsNotAPdfIsRefusedAndNothingIsStored() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.send("My CV.", "cv.pdf", "Java developer".getBytes(UTF_8),
                "application/pdf");

        assertThat(response.statusCode()).isEqualTo(415);
        assertProblem(response);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void aPdfThatIsCutOffIsRefusedAndNothingIsStored() throws Exception {
        User user = newUser();
        byte[] cut = TestPdfs.cutOffBeforeItsPages();

        HttpResponse<String> response = user.send("My CV.", "cv.pdf", cut);

        assertThat(response.statusCode()).isEqualTo(415);
        assertThat(json(response).path("reason").asString()).isEqualTo("NOT_A_PDF");
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void aPdfThatNeedsAPasswordIsRefused() throws Exception {
        User user = newUser();

        assertThat(user.send("My CV.", "cv.pdf", TestPdfs.withPassword()).statusCode()).isEqualTo(415);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void aPdfOver20PagesIsRefusedAndOneOf20IsNot() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("Which?"));

        HttpResponse<String> tooLong = user.send("My CV.", "cv.pdf", TestPdfs.withPages(21));
        assertThat(tooLong.statusCode()).isEqualTo(413);
        assertProblem(tooLong);
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");

        assertThat(user.send("My CV.", "cv.pdf", TestPdfs.withPages(20)).statusCode()).isEqualTo(200);
    }

    @Test
    void aFileOver10MegabytesIsRefused() throws Exception {
        User user = newUser();
        byte[] big = new byte[10 * 1024 * 1024 + 1];

        HttpResponse<String> response = user.send("My CV.", "cv.pdf", big, "application/pdf");

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(ANTHROPIC.requests()).isEmpty();
        assertThat(json(user.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    @Test
    void aSecondFileInTheChatIsRefused() throws Exception {
        User user = newUser();
        ANTHROPIC.answerInOrder(ask("Which?"));
        user.send("My CV.", "cv.pdf", TestPdfs.withPages(1));

        HttpResponse<String> response = user.send("Another.", "other.pdf", TestPdfs.withPages(1));

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(json(user.getChat()).path("messages")).hasSize(2);
        assertThat(ANTHROPIC.requests()).hasSize(1);
    }

    @Test
    void theUserMessageAndFileAreStoredEvenWhenTheTurnFails() throws Exception {
        User user = newUser();
        ANTHROPIC.answerWith(request -> Reply.error(500));

        user.send("My CV.", "cv.pdf", TestPdfs.withPages(1));

        assertThat(json(user.getChat()).path("fileName").asString()).isEqualTo("cv.pdf");
        assertThat(json(user.getChat()).path("messages").get(0).path("text").asString()).isEqualTo("My CV.");
    }

    // ---- Who may ask

    @Test
    void withoutASessionTheChatIsNotThere() throws Exception {
        HttpRequest.Builder get = anonymous(CHAT).GET();
        HttpRequest.Builder post = anonymous(CHAT)
                .header("Cookie", "XSRF-TOKEN=token")
                .header("X-XSRF-TOKEN", "token")
                .POST(BodyPublishers.noBody());

        assertThat(client.send(get.build(), BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        assertThat(client.send(post.build(), BodyHandlers.ofString()).statusCode()).isEqualTo(401);
    }

    @Test
    void aTurnWithoutACsrfTokenIsForbidden() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.send("Java.", null, null, null, false);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(ANTHROPIC.requests()).isEmpty();
    }

    @Test
    void everyoneSeesOnlyTheirOwnChat() throws Exception {
        User first = newUser();
        User second = newUser();
        ANTHROPIC.answerInOrder(ask("Which?"));
        first.send("Java.");

        assertThat(json(second.getChat()).path("status").asString()).isEqualTo("NONE");
    }

    // ---- Helpers

    private record Event(String name, JsonNode data) {
    }

    private class User {

        private final UUID id = UUID.randomUUID();
        private final String session = sessionJwt(id);
        private final String csrfToken = UUID.randomUUID().toString();

        HttpResponse<String> getChat() throws IOException, InterruptedException {
            return client.send(request(CHAT).GET().build(), BodyHandlers.ofString());
        }

        HttpResponse<String> send(String text) {
            return send(text, null, null, null, true);
        }

        HttpResponse<String> send(String text, String fileName, byte[] file) {
            return send(text, fileName, file, "application/pdf", true);
        }

        HttpResponse<String> send(String text, String fileName, byte[] file, String fileType) {
            return send(text, fileName, file, fileType, true);
        }

        HttpResponse<String> send(String text, String fileName, byte[] file, String fileType, boolean withCsrf) {
            String boundary = "----test" + UUID.randomUUID();
            byte[] body = multipart(boundary, text, fileName, file, fileType);
            HttpRequest.Builder request = anonymous(CHAT)
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(BodyPublishers.ofByteArray(body));
            if (withCsrf) {
                request.header("X-XSRF-TOKEN", csrfToken);
            }
            try {
                return client.send(request.build(), BodyHandlers.ofString());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }

        /** Sends a message by hand and returns the connection, which the caller closes to leave. */
        Socket sendAndLeave(String text) throws IOException {
            String boundary = "----test" + UUID.randomUUID();
            byte[] body = multipart(boundary, text, null, null, null);
            Socket socket = new Socket("localhost", port);
            OutputStream out = socket.getOutputStream();
            out.write(("POST " + CHAT + " HTTP/1.1\r\nHost: localhost\r\n"
                    + "Cookie: session=" + session + "; XSRF-TOKEN=" + csrfToken + "\r\n"
                    + "X-XSRF-TOKEN: " + csrfToken + "\r\n"
                    + "Content-Type: multipart/form-data; boundary=" + boundary + "\r\n"
                    + "Content-Length: " + body.length + "\r\n\r\n").getBytes(UTF_8));
            out.write(body);
            out.flush();
            return socket;
        }

        private byte[] multipart(String boundary, String text, String fileName, byte[] file, String fileType) {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            if (text != null) {
                part(body, boundary, "name=\"text\"", null, text.getBytes(UTF_8));
            }
            if (file != null) {
                part(body, boundary, "name=\"file\"; filename=\"" + fileName + "\"", fileType, file);
            }
            body.writeBytes(("--" + boundary + "--\r\n").getBytes(UTF_8));
            return body.toByteArray();
        }

        /** The chat as it stands when the agent has asked something. */
        void startChat() {
            jdbc.sql("insert into onboarding_chats (account_id, status) values (?, 'OPEN')").param(id).update();
        }

        void addMessage(String role, String text) {
            jdbc.sql("insert into onboarding_messages (account_id, role, text) values (?, ?, ?)")
                    .params(id, role, text)
                    .update();
        }

        void addSkill(int skillId) {
            jdbc.sql("insert into user_skills (account_id, skill_id, level, years, source) "
                    + "values (?, ?, 'BASIC', 1, 'PROFILE')").params(id, skillId).update();
        }

        int skillCount() {
            return jdbc.sql("select count(*) from user_skills where account_id = ?")
                    .param(id).query(Integer.class).single();
        }

        private HttpRequest.Builder request(String path) {
            return anonymous(path)
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken);
        }
    }

    private User newUser() {
        User user = new User();
        jdbc.sql("insert into accounts (id, email) values (?, ?)")
                .params(user.id, user.id + "@example.com")
                .update();
        return user;
    }

    private HttpRequest.Builder anonymous(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static void part(ByteArrayOutputStream body, String boundary, String disposition, String contentType,
            byte[] content) {
        String header = "--" + boundary + "\r\nContent-Disposition: form-data; " + disposition
                + (contentType == null ? "" : "\r\nContent-Type: " + contentType) + "\r\n\r\n";
        body.writeBytes(header.getBytes(UTF_8));
        body.writeBytes(content);
        body.writeBytes("\r\n".getBytes(UTF_8));
    }

    private static Reply ask(String text) {
        return Reply.toolUse("ask_question", Map.of("text", text));
    }

    private static Reply addSkill(int skillId, String level, int years) {
        return Reply.toolUse("add_skill", Map.of("skill_id", skillId, "level", level, "years", years));
    }

    private static Reply finish(String message, List<String> notInCatalog) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("message", message);
        input.put("not_in_catalog", notInCatalog);
        return Reply.toolUse("finish", input);
    }

    private static List<String> toolNames(JsonNode request) {
        List<String> names = new ArrayList<>();
        request.path("tools").forEach(tool -> names.add(tool.path("name").asString()));
        return names;
    }

    private static List<String> eventNames(HttpResponse<String> response) {
        return events(response).stream().map(Event::name).toList();
    }

    /** The events of an event stream, in order. */
    private static List<Event> events(HttpResponse<String> response) {
        List<Event> events = new ArrayList<>();
        for (String block : response.body().split("\n\n")) {
            String name = null;
            String data = null;
            for (String line : block.split("\n")) {
                if (line.startsWith("event:")) {
                    name = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    data = line.substring("data:".length()).trim();
                }
            }
            if (name != null) {
                events.add(new Event(name, JsonMapper.shared().readTree(data)));
            }
        }
        return events;
    }

    private static void assertProblem(HttpResponse<String> response) {
        assertThat(response.headers().firstValue("content-type")).hasValueSatisfying(type ->
                assertThat(type).contains("application/problem+json"));
    }

    private static JsonNode json(HttpResponse<String> response) {
        return json(response.body());
    }

    private static JsonNode json(String text) {
        return JsonMapper.shared().readTree(text);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String sessionJwt(UUID accountId) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(accountId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        return NimbusJwtEncoder.withSecretKey(new SecretKeySpec(KEY, "HmacSHA256")).build()
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static byte[] randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
