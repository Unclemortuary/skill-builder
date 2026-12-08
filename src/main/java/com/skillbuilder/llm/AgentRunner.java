package com.skillbuilder.llm;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

/**
 * The tool-use loop shared by the agents: ask the model, run the tools it calls, send the results back,
 * and repeat until a tool ends the turn. It fails with {@link AgentFailedException} when the model
 * refuses or stops early, a call fails after its retries, or the turn is out of time.
 */
@Component
public class AgentRunner {

    /** Counts thinking too, so it is well above what an answer needs. */
    private static final long MAX_TOKENS = 8192;

    /** What the model calls the tool, and the JSON it passes. */
    public interface ToolHandler {
        ToolResult handle(String toolName, JsonValue input);
    }

    /**
     * What a tool gives back to the model.
     *
     * @param content   text for the model
     * @param isError   the tool failed, and the model is told so
     * @param endsTurn  the turn is over: the model gets no further call
     */
    public record ToolResult(String content, boolean isError, boolean endsTurn) {

        public static ToolResult ok(String content) {
            return new ToolResult(content, false, false);
        }

        public static ToolResult error(String content) {
            return new ToolResult(content, true, false);
        }

        public static ToolResult endTurn() {
            return new ToolResult("", false, true);
        }
    }

    /**
     * One turn.
     *
     * @param messages  the conversation so far. It ends with a user message.
     * @param reminder  what to tell the model, once, if it answers without calling any tool
     */
    public record Run(String system, List<Tool> tools, List<MessageParam> messages, ToolHandler handler,
            String reminder) {
    }

    private final AnthropicClient client;
    private final LlmProperties properties;
    /** Calls run here, so that the turn can stop waiting for one that takes too long. */
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    AgentRunner(AnthropicClient client, LlmProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    /** The time one turn may take. */
    public Duration turnTimeout() {
        return properties.turnTimeout();
    }

    @PreDestroy
    void stop() {
        calls.shutdownNow();
    }

    /** Returns when a tool ends the turn. */
    public void run(Run run) {
        long deadline = System.nanoTime() + properties.turnTimeout().toNanos();
        List<MessageParam> messages = new ArrayList<>(run.messages());
        boolean reminded = false;
        while (true) {
            Message reply = call(request(run, messages), deadline);
            failUnlessWorking(reply);
            messages.add(reply.toParam());

            // Thinking blocks can come first, so blocks are read by type
            List<ToolUseBlock> toolUses = reply.content().stream()
                    .filter(ContentBlock::isToolUse)
                    .map(ContentBlock::asToolUse)
                    .toList();
            if (toolUses.isEmpty()) {
                if (reminded) {
                    throw new AgentFailedException("The model answered twice without calling a tool.");
                }
                reminded = true;
                messages.add(MessageParam.ofUser(run.reminder()));
                continue;
            }

            List<ContentBlockParam> results = new ArrayList<>();
            for (ToolUseBlock toolUse : toolUses) {
                ToolResult result = run.handler().handle(toolUse.name(), toolUse._input());
                if (result.endsTurn()) {
                    return;
                }
                results.add(ContentBlockParam.ofToolResult(toolResult(toolUse, result)));
            }
            // All the results of one assistant turn go in one user message
            messages.add(MessageParam.ofUserOfContentBlockParams(results));
        }
    }

    private MessageCreateParams request(Run run, List<MessageParam> messages) {
        // No temperature or prefill: the model does not accept them. Thinking is on by default.
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(properties.model())
                .maxTokens(MAX_TOKENS)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.of(properties.effort())).build())
                .system(run.system());
        run.tools().forEach(request::addTool);
        messages.forEach(request::addMessage);
        return request.build();
    }

    private Message call(MessageCreateParams request, long deadline) {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw new AgentFailedException("The turn ran out of time.");
        }
        Future<Message> call = calls.submit(() -> client.messages().create(request));
        try {
            return call.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            call.cancel(true);
            throw new AgentFailedException("The turn ran out of time.", e);
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
            throw new AgentFailedException("The turn was stopped.", e);
        } catch (ExecutionException e) {
            throw new AgentFailedException("The model call failed: " + e.getCause().getMessage(), e.getCause());
        }
    }

    private static void failUnlessWorking(Message reply) {
        StopReason stopReason = reply.stopReason().orElse(StopReason.END_TURN);
        if (stopReason.equals(StopReason.REFUSAL)) {
            throw new AgentFailedException("The model refused.");
        }
        if (stopReason.equals(StopReason.MAX_TOKENS)) {
            throw new AgentFailedException("The model ran out of tokens.");
        }
        if (stopReason.equals(StopReason.PAUSE_TURN) || stopReason.equals(StopReason.MODEL_CONTEXT_WINDOW_EXCEEDED)) {
            throw new AgentFailedException("The model stopped with " + stopReason.asString() + ".");
        }
    }

    private static ToolResultBlockParam toolResult(ToolUseBlock toolUse, ToolResult result) {
        ToolResultBlockParam.Builder block = ToolResultBlockParam.builder()
                .toolUseId(toolUse.id())
                .content(result.content());
        if (result.isError()) {
            block.isError(true);
        }
        return block.build();
    }
}
