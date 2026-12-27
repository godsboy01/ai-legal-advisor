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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地 CUSTOM 端点关闭思考，避免 vLLM 把 max_tokens 耗在 reasoning 上导致正文为空。
 */
class OpenAiCompatCustomThinkingTests {

    private HttpServer server;
    private String baseUrl;
    private final List<String> bodies = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String json = "{\"id\":\"chatcmpl-test\",\"object\":\"chat.completion\",\"choices\":[{"
                    + "\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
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
    void customEndpointDisablesThinking() {
        OpenAiCompatClientFactory factory = new OpenAiCompatClientFactory(new LlmProperties());
        LlmModelBeans beans = factory.buildEphemeral(baseUrl, "", "local-model");

        String reply = factory.chat(beans, List.of(new LlmMessage("user", "请只回复：ok")));

        assertEquals("ok", reply);
        assertEquals(1, bodies.size());
        String body = bodies.get(0).replace(" ", "");
        assertTrue(body.contains("\"enable_thinking\":false"), body);
    }
}
