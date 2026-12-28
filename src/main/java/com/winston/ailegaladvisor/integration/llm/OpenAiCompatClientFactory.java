package com.winston.ailegaladvisor.integration.llm;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.http.client.jdk.JdkHttpClientBuilder;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * OpenAI 兼容客户端工厂：按 endpoint 缓存同步/流式 Model，并执行 chat / streamChat。
 * CUSTOM 允许空 Key；会把多条 system 合并成一条，并强制 HTTP/1.1。
 */
@Slf4j
@Component
public class OpenAiCompatClientFactory {

    private final LlmProperties llmProperties;
    private final Map<String, LlmModelBeans> cache = new ConcurrentHashMap<>();

    public OpenAiCompatClientFactory(LlmProperties llmProperties) {
        this.llmProperties = llmProperties;
    }

    public LlmModelBeans getOrCreate(LlmEndpoint endpoint) {
        if (endpoint == null) {
            throw new IllegalStateException("LLM 端点缺少 apiKey");
        }
        // 【学习】CUSTOM 本地端点允许空 Key；云端厂商缺 Key 则直接失败，避免带着空凭证去打公网
        if (!StringUtils.hasText(endpoint.apiKey()) && !"CUSTOM".equalsIgnoreCase(endpoint.vendor())) {
            throw new IllegalStateException("LLM 端点缺少 apiKey");
        }
        return cache.computeIfAbsent(endpoint.cacheKey(), key -> build(endpoint));
    }

    public void invalidateAll() {
        cache.clear();
    }

    public void invalidateProvider(Long providerId) {
        if (providerId == null) {
            return;
        }
        String prefix = providerId + "|";
        cache.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public LlmModelBeans buildEphemeral(String baseUrl, String apiKey, String model) {
        return build(new LlmEndpoint(null, "test", "CUSTOM", baseUrl, apiKey, model, null, true));
    }

    public String chat(LlmModelBeans beans, List<LlmMessage> messages) {
        try {
            ChatResponse response = beans.chatModel().chat(toChatMessages(messages));
            if (response == null || response.aiMessage() == null) {
                return "";
            }
            String text = response.aiMessage().text();
            return text == null ? "" : text;
        } catch (Exception e) {
            throw new IllegalStateException("LLM 同步调用异常: " + e.getMessage(), e);
        }
    }

    public void streamChat(LlmModelBeans beans, List<LlmMessage> messages,
                           Consumer<String> onDelta, BooleanSupplier cancelled) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        AtomicBoolean finished = new AtomicBoolean(false);

        Runnable finish = () -> {
            if (finished.compareAndSet(false, true)) {
                latch.countDown();
            }
        };

        beans.streamingChatModel().chat(toChatMessages(messages), new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                if (cancelled.getAsBoolean()) {
                    errorRef.compareAndSet(null, new StreamCancelledException());
                    finish.run();
                    return;
                }
                if (partialResponse != null && !partialResponse.isEmpty()) {
                    onDelta.accept(partialResponse);
                }
            }

            @Override
            public void onCompleteResponse(ChatResponse completeResponse) {
                if (cancelled.getAsBoolean()) {
                    errorRef.compareAndSet(null, new StreamCancelledException());
                }
                finish.run();
            }

            @Override
            public void onError(Throwable error) {
                errorRef.compareAndSet(null, error);
                finish.run();
            }
        });

        try {
            if (!latch.await(5, TimeUnit.MINUTES)) {
                throw new IllegalStateException("LLM 流式调用超时");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM 流式调用被中断", e);
        }

        Throwable error = errorRef.get();
        if (error instanceof StreamCancelledException cancelledEx) {
            throw cancelledEx;
        }
        if (error != null) {
            throw new IllegalStateException("LLM 流式调用异常: " + error.getMessage(), error);
        }
        if (cancelled.getAsBoolean()) {
            throw new StreamCancelledException();
        }
    }

    private LlmModelBeans build(LlmEndpoint endpoint) {
        String baseUrl = LlmModelConfig.normalizeBaseUrl(endpoint.baseUrl());
        Integer maxTokens = llmProperties.getMaxTokens();
        String model = StringUtils.hasText(endpoint.model()) ? endpoint.model() : llmProperties.getModel();

        String apiKey = LlmApiKeys.forClient(endpoint.apiKey());
        boolean disableThinking = "CUSTOM".equalsIgnoreCase(endpoint.vendor());
        var chatBuilder = OpenAiChatModel.builder()
                .httpClientBuilder(http11ClientBuilder())
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(model)
                .maxTokens(maxTokens)
                .timeout(Duration.ofMinutes(5));
        var streamBuilder = OpenAiStreamingChatModel.builder()
                .httpClientBuilder(http11ClientBuilder())
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(model)
                .maxTokens(maxTokens)
                .timeout(Duration.ofMinutes(5));
        if (disableThinking) {
            Map<String, Object> noThink = Map.of(
                    "chat_template_kwargs", Map.of("enable_thinking", false));
            chatBuilder.customParameters(noThink);
            streamBuilder.customParameters(noThink);
        }
        ChatModel chatModel = chatBuilder.build();
        StreamingChatModel streamingChatModel = streamBuilder.build();

        log.info("【学习】LLM 客户端已缓存 name={} model={} baseUrl={}",
                endpoint.name(), model, baseUrl);
        return new LlmModelBeans(chatModel, streamingChatModel);
    }

    private static List<ChatMessage> toChatMessages(List<LlmMessage> messages) {
        List<String> systemParts = new ArrayList<>();
        List<ChatMessage> rest = new ArrayList<>();
        for (LlmMessage message : messages) {
            String role = message.getRole() == null ? "" : message.getRole().toLowerCase();
            String content = message.getContent() == null ? "" : message.getContent();
            switch (role) {
                case "system" -> {
                    if (!content.isBlank()) {
                        systemParts.add(content);
                    }
                }
                case "assistant" -> rest.add(AiMessage.from(content));
                default -> rest.add(UserMessage.from(content));
            }
        }
        List<ChatMessage> result = new ArrayList<>();
        if (!systemParts.isEmpty()) {
            // Qwen / vLLM 只接受一条位于开头的 system。
            result.add(SystemMessage.from(String.join("\n\n", systemParts)));
        }
        result.addAll(rest);
        return result;
    }

    /**
     * JDK 默认会发 h2c Upgrade；部分本地 OpenAI 兼容服务会因此丢掉 JSON body。
     */
    static JdkHttpClientBuilder http11ClientBuilder() {
        return new JdkHttpClientBuilder()
                .httpClientBuilder(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1));
    }
}
