package com.skillbuilder.llm;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Stands in for the Anthropic API on a local port, so tests need no key and no network. Tests point the
 * client at {@link #baseUrl()}, script the replies, and read back the requests the app sent.
 */
public final class FakeAnthropic implements AutoCloseable {

    /** What the fake sends back for one request. */
    public record Reply(int status, String body, long delayMillis) {

        /** The assistant calls one tool. */
        public static Reply toolUse(String name, Map<String, ?> input) {
            return message("tool_use", List.of(toolUseBlock("toolu_" + name, name, input)));
        }

        /** The assistant calls several tools at once. */
        public static Reply toolUses(Map<String, Map<String, ?>> calls) {
            List<Map<String, Object>> blocks = new ArrayList<>();
            calls.forEach((name, input) -> blocks.add(toolUseBlock("toolu_" + name, name, input)));
            return message("tool_use", blocks);
        }

        /** A thinking block, then a tool call, as the model sends them. */
        public static Reply thinkingThenToolUse(String name, Map<String, ?> input) {
            return message("tool_use", List.of(
                    Map.of("type", "thinking", "thinking", "Let me look.", "signature", "sig-1"),
                    toolUseBlock("toolu_" + name, name, input)));
        }

        /** The assistant answers with text only, without calling a tool. */
        public static Reply text(String text) {
            return message("end_turn", List.of(Map.of("type", "text", "text", text)));
        }

        public static Reply stopped(String stopReason) {
            return message(stopReason, List.of(Map.of("type", "text", "text", "...")));
        }

        public static Reply error(int status) {
            return new Reply(status, "{\"type\":\"error\",\"error\":{\"type\":\"api_error\",\"message\":\"boom\"}}", 0);
        }

        /** What the real API answers to a message without content. */
        static Reply invalidRequest() {
            return new Reply(400, "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\","
                    + "\"message\":\"messages: content must not be empty\"}}", 0);
        }

        public Reply after(long millis) {
            return new Reply(status, body, millis);
        }

        private static Reply message(String stopReason, List<?> content) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", "msg_1");
            body.put("type", "message");
            body.put("role", "assistant");
            body.put("model", "claude-haiku-5-5");
            body.put("content", content);
            body.put("stop_reason", stopReason);
            body.put("stop_sequence", null);
            body.put("usage", Map.of("input_tokens", 10, "output_tokens", 5));
            return new Reply(200, JSON.writeValueAsString(body), 0);
        }

        private static Map<String, Object> toolUseBlock(String id, String name, Map<String, ?> input) {
            return Map.of("type", "tool_use", "id", id, "name", name, "input", input);
        }
    }

    private static final JsonMapper JSON = JsonMapper.shared();

    private final HttpServer server;
    private final List<JsonNode> requests = Collections.synchronizedList(new ArrayList<>());
    private volatile Function<JsonNode, Reply> handler = request -> Reply.error(500);

    public FakeAnthropic() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/v1/messages", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Decides the reply to every request. */
    public void answerWith(Function<JsonNode, Reply> handler) {
        this.handler = handler;
    }

    /** The replies, one per request in this order. Requests after the last one get the last reply. */
    public void answerInOrder(Reply... replies) {
        List<Reply> queue = List.of(replies);
        int[] next = {0};
        answerWith(request -> queue.get(Math.min(next[0]++, queue.size() - 1)));
    }

    public void forget() {
        requests.clear();
        handler = request -> Reply.error(500);
    }

    /** The requests received so far, as JSON, oldest first. */
    public List<JsonNode> requests() {
        synchronized (requests) {
            return List.copyOf(requests);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    /** The real API refuses a message with no content, or with a text block that is empty. */
    private static boolean hasEmptyContent(JsonNode request) {
        for (JsonNode message : request.path("messages")) {
            JsonNode content = message.path("content");
            if (content.isString() ? content.asString().isEmpty() : content.isEmpty()) {
                return true;
            }
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asString()) && block.path("text").asString().isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private void handle(HttpExchange exchange) throws IOException {
        JsonNode request = JSON.readTree(exchange.getRequestBody().readAllBytes());
        requests.add(request);
        Reply reply = hasEmptyContent(request) ? Reply.invalidRequest() : handler.apply(request);
        if (reply.delayMillis() > 0) {
            try {
                Thread.sleep(reply.delayMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] body = reply.body().getBytes(UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(reply.status(), body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        } catch (IOException e) {
            // The client gave up waiting
        }
    }
}
