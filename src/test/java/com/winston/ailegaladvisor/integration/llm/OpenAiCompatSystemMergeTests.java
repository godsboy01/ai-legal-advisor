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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Qwen / vLLM 只接受一条位于开头的 system 消息。
 */
class OpenAiCompatSystemMergeTests {

    private static final Pattern ROLE = Pattern.compile("\"role\"\\s*:\\s*\"([^\"]+)\"");

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger rejectCount = new AtomicInteger();
    private final List<String> bodies = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            bodies.add(body);
            List<String> roles = rolesOf(body);
            long systemCount = roles.stream().filter("system"::equals).count();
            boolean lateSystem = false;
            for (int i = 1; i < roles.size(); i++) {
                if ("system".equals(roles.get(i))) {
                    lateSystem = true;
                }
            }
            if (systemCount > 1 || lateSystem) {
                rejectCount.incrementAndGet();
                write(exchange, 400, "{\"error\":{\"message\":\"System message must be at the beginning.\",\"code\":400}}");
                return;
            }
            write(exchange, 200, "{\"id\":\"chatcmpl-test\",\"object\":\"chat.completion\",\"choices\":[{"
                    + "\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}");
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
    void twoLeadingSystemMessagesAreMergedBeforeSend() {
        OpenAiCompatClientFactory factory = new OpenAiCompatClientFactory(new LlmProperties());
        LlmModelBeans beans = factory.buildEphemeral(baseUrl, "", "local-model");

        String reply = factory.chat(beans, List.of(
                new LlmMessage("system", "你是法律顾问"),
                new LlmMessage("system", "检索片段"),
                new LlmMessage("user", "请只回复：ok")));

        assertEquals("ok", reply);
        assertEquals(0, rejectCount.get());
        assertEquals(1, bodies.size());
        List<String> roles = rolesOf(bodies.get(0));
        assertEquals(List.of("system", "user"), roles);
        assertTrue(bodies.get(0).contains("你是法律顾问"));
        assertTrue(bodies.get(0).contains("检索片段"));
    }

    private static List<String> rolesOf(String body) {
        Matcher matcher = ROLE.matcher(body);
        java.util.ArrayList<String> roles = new java.util.ArrayList<>();
        while (matcher.find()) {
            roles.add(matcher.group(1));
        }
        return roles;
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
}
