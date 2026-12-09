package com.skillbuilder.llm;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static com.skillbuilder.llm.FakeAnthropic.Reply;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The tool-use loop, against a stand-in for the Anthropic API. No Spring and no database. */
class AgentRunnerTest {

    private static final String TOOLS = """
            [
              {"name": "echo", "description": "Gives the text back.", "strict": true,
               "input_schema": {"type": "object", "properties": {"text": {"type": "string"}},
                                "required": ["text"], "additionalProperties": false}},
              {"name": "stop", "description": "Ends the turn.", "strict": true,
               "input_schema": {"type": "object", "properties": {}, "additionalProperties": false}}
            ]
            """;

    private final FakeAnthropic anthropic = new FakeAnthropic();
    private final List<String> calls = new ArrayList<>();

    @AfterEach
    void stopFake() {
        anthropic.close();
    }

    @Test
    void sendsToolResultsBackUntilAToolEndsTheTurn() {
        anthropic.answerInOrder(
                Reply.toolUse("echo", Map.of("text", "hello")),
                Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        assertThat(calls).containsExactly("echo", "stop");
        JsonNode second = anthropic.requests().get(1);
        assertThat(second.path("messages")).hasSize(3);
        assertThat(second.path("messages").get(1).path("role").asString()).isEqualTo("assistant");
        JsonNode result = second.path("messages").get(2).path("content").get(0);
        assertThat(result.path("type").asString()).isEqualTo("tool_result");
        assertThat(result.path("tool_use_id").asString()).isEqualTo("toolu_echo");
        assertThat(result.path("content").asString()).isEqualTo("echo: hello");
    }

    @Test
    void sendsTheModelAndEffortAndNoSamplingSettings() {
        anthropic.answerInOrder(Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        JsonNode request = anthropic.requests().getFirst();
        assertThat(request.path("model").asString()).isEqualTo("claude-haiku-5-5");
        assertThat(request.path("output_config").path("effort").asString()).isEqualTo("medium");
        assertThat(request.path("system").asString()).isEqualTo("You help.");
        assertThat(request.path("tools")).extracting(tool -> tool.path("name").asString())
                .containsExactly("echo", "stop");
        assertThat(request.path("tools").get(0).path("strict").asBoolean()).isTrue();
        assertThat(request.has("temperature")).isFalse();
        assertThat(request.has("top_p")).isFalse();
        assertThat(request.has("top_k")).isFalse();
        assertThat(request.has("thinking")).isFalse();
        assertThat(request.has("tool_choice")).isFalse();
    }

    @Test
    void keepsThinkingBlocksWhenItContinues() {
        anthropic.answerInOrder(
                Reply.thinkingThenToolUse("echo", Map.of("text", "x")),
                Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        JsonNode assistant = anthropic.requests().get(1).path("messages").get(1).path("content");
        assertThat(assistant.get(0).path("type").asString()).isEqualTo("thinking");
        assertThat(assistant.get(0).path("signature").asString()).isEqualTo("sig-1");
        assertThat(assistant.get(1).path("type").asString()).isEqualTo("tool_use");
    }

    @Test
    void returnsAllResultsOfOneAssistantTurnInOneUserMessage() {
        Map<String, Map<String, ?>> both = new LinkedHashMap<>();
        both.put("echo", Map.of("text", "a"));
        both.put("unknown_tool", Map.of());
        anthropic.answerInOrder(Reply.toolUses(both), Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        JsonNode results = anthropic.requests().get(1).path("messages").get(2).path("content");
        assertThat(results).hasSize(2);
        assertThat(results.get(0).has("is_error")).isFalse();
        assertThat(results.get(1).path("is_error").asBoolean()).isTrue();
    }

    @Test
    void reportsAFailedToolToTheModelAndGoesOn() {
        anthropic.answerInOrder(
                Reply.toolUse("echo", Map.of("text", "fail")),
                Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        JsonNode result = anthropic.requests().get(1).path("messages").get(2).path("content").get(0);
        assertThat(result.path("is_error").asBoolean()).isTrue();
        assertThat(result.path("content").asString()).isEqualTo("That did not work.");
    }

    @Test
    void failsWhenTheModelRefuses() {
        anthropic.answerInOrder(Reply.stopped("refusal"));

        assertThatThrownBy(() -> runner(Duration.ofSeconds(10)).run(run()))
                .isInstanceOf(AgentFailedException.class);
    }

    @Test
    void failsWhenTheModelRunsOutOfTokens() {
        anthropic.answerInOrder(Reply.stopped("max_tokens"));

        assertThatThrownBy(() -> runner(Duration.ofSeconds(10)).run(run()))
                .isInstanceOf(AgentFailedException.class);
    }

    @Test
    void retriesAFailingCallAndThenFails() {
        anthropic.answerWith(request -> Reply.error(500));

        assertThatThrownBy(() -> runner(Duration.ofSeconds(30)).run(run()))
                .isInstanceOf(AgentFailedException.class);

        // The call and two retries
        assertThat(anthropic.requests()).hasSize(3);
    }

    @Test
    void succeedsWhenARetryWorks() {
        anthropic.answerInOrder(Reply.error(529), Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(30)).run(run());

        assertThat(calls).containsExactly("stop");
        assertThat(anthropic.requests()).hasSize(2);
    }

    @Test
    void failsWhenTheTurnTakesLongerThanItsTimeLimit() {
        anthropic.answerInOrder(Reply.toolUse("stop", Map.of()).after(5_000));
        AgentRunner runner = runner(Duration.ofMillis(500));

        long started = System.nanoTime();
        assertThatThrownBy(() -> runner.run(run())).isInstanceOf(AgentFailedException.class);

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void remindsTheModelOnceWhenItAnswersWithoutEndingTheTurn() {
        anthropic.answerInOrder(Reply.text("Hmm."), Reply.toolUse("stop", Map.of()));

        runner(Duration.ofSeconds(10)).run(run());

        JsonNode last = anthropic.requests().get(1).path("messages").get(2);
        assertThat(last.path("role").asString()).isEqualTo("user");
        assertThat(last.path("content").asString()).isEqualTo("Call stop.");
    }

    @Test
    void failsWhenTheModelStillDoesNotEndTheTurnAfterTheReminder() {
        anthropic.answerInOrder(Reply.text("Hmm."), Reply.text("Hmm."));

        assertThatThrownBy(() -> runner(Duration.ofSeconds(10)).run(run()))
                .isInstanceOf(AgentFailedException.class);
        assertThat(anthropic.requests()).hasSize(2);
    }

    private record Echo(String text) {
    }

    private AgentRunner runner(Duration turnTimeout) {
        LlmProperties properties = new LlmProperties(
                "test-key", anthropic.baseUrl(), "claude-haiku-5-5", "medium", turnTimeout, 2);
        return new AgentRunner(new AnthropicConfig().anthropicClient(properties), properties);
    }

    private AgentRunner.Run run() {
        List<Tool> tools = ToolDefinitions.read(TOOLS);
        return new AgentRunner.Run("You help.", tools, List.of(MessageParam.ofUser("Hi")), this::handle, "Call stop.");
    }

    private AgentRunner.ToolResult handle(String name, JsonValue input) {
        calls.add(name);
        return switch (name) {
            case "echo" -> {
                String text = input.convert(Echo.class).text();
                yield text.equals("fail")
                        ? AgentRunner.ToolResult.error("That did not work.")
                        : AgentRunner.ToolResult.ok("echo: " + text);
            }
            case "stop" -> AgentRunner.ToolResult.endTurn();
            default -> AgentRunner.ToolResult.error("Unknown tool " + name);
        };
    }
}
