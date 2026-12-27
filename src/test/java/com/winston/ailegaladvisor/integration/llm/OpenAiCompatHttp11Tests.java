package com.winston.ailegaladvisor.integration.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地 OpenAI 兼容端点必须走 HTTP/1.1。
 * vLLM 对 JDK 客户端默认的 h2c Upgrade 会丢掉 JSON body。
 */
class OpenAiCompatHttp11Tests {

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger upgradeCount = new AtomicInteger();
    private final AtomicInteger emptyBodyCount = new AtomicInteger();
    private final List<String> bodies = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            boolean upgrade = exchange.getRequestHeaders().containsKey("Upgrade");
            byte[] raw = exchange.getRequestBody().readAllBytes();
            String body = new String(raw, StandardCharsets.UTF_8);
            bodies.add(body);
            if (upgrade) {
                upgradeCount.incrementAndGet();
                write(exchange, 400, missingBody());
                return;
            }
            if (body.isBlank()) {
                emptyBodyCount.incrementAndGet();
                write(exchange, 400, missingBody());
                return;
            }
            boolean stream = body.contains("\"stream\" : true") || body.contains("\"stream\":true");
            if (stream) {
                writeSse(exchange);
            } else {
                write(exchange, 200, completion("ok"));
            }
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void syncChatKeepsJsonBodyWithoutH2cUpgrade() {
        OpenAiCompatClientFactory factory = new OpenAiCompatClientFactory(new LlmProperties());
        LlmModelBeans beans = factory.buildEphemeral(baseUrl, "", "local-model");

        String reply = factory.chat(beans, List.of(new LlmMessage("user", "请只回复：ok")));

        assertEquals("ok", reply);
        assertEquals(0, upgradeCount.get(), "请求不能带 h2c Upgrade");
        assertEquals(0, emptyBodyCount.get(), "JSON body 不能丢");
        assertFalse(bodies.isEmpty());
        assertTrue(bodies.get(0).contains("local-model"));
    }

    @Test
    void streamChatKeepsJsonBodyWithoutH2cUpgrade() {
        OpenAiCompatClientFactory factory = new OpenAiCompatClientFactory(new LlmProperties());
        LlmModelBeans beans = factory.buildEphemeral(baseUrl, "", "local-model");
        StringBuilder collected = new StringBuilder();

        factory.streamChat(beans, List.of(new LlmMessage("user", "请只回复：ok")),
                collected::append, () -> false);

        assertEquals("ok", collected.toString());
        assertEquals(0, upgradeCount.get(), "流式请求不能带 h2c Upgrade");
        assertEquals(0, emptyBodyCount.get(), "流式 JSON body 不能丢");
    }

    private static String missingBody() {
        return "{\"error\":{\"message\":\"Field required\",\"type\":\"Bad Request\",\"code\":400}}";
    }

    private static String completion(String content) {
        return "{\"id\":\"chatcmpl-test\",\"object\":\"chat.completion\",\"choices\":[{"
                + "\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"" + content + "\"},"
                + "\"finish_reason\":\"stop\"}]}";
    }

    private static void write(com.sun.net.httpserver.HttpExchange exchange, int status, String json)
            throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void writeSse(com.sun.net.httpserver.HttpExchange exchange) throws IOException {
        String sse = "data: {\"id\":\"chatcmpl-test\",\"object\":\"chat.completion.chunk\",\"choices\":[{"
                + "\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"id\":\"chatcmpl-test\",\"object\":\"chat.completion.chunk\",\"choices\":[{"
                + "\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
        byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
