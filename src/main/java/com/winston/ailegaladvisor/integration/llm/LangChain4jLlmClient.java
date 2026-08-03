package com.winston.ailegaladvisor.integration.llm;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 基于 LangChain4j 的 OpenAI 兼容客户端（同步 + 流式）。
 * <p>
 * 【学习】DeepSeek 走 OpenAI 兼容协议；流式时 onPartialResponse 每来一段文本就回调 onDelta，
 * 上层 ChatService 再把它塞进 SseEmitter。cancelled 为 true 时尽快结束 latch，不再转发增量。
 */
@Slf4j
@Component
public class LangChain4jLlmClient implements LlmClient {

    private final LlmProperties llmProperties;

    public LangChain4jLlmClient(LlmProperties llmProperties) {
        this.llmProperties = llmProperties;
    }

    @Override
    public String chat(List<LlmMessage> messages) {
        try {
            ChatResponse response = chatModel().chat(toChatMessages(messages));
            if (response == null || response.aiMessage() == null) {
                return "";
            }
            String text = response.aiMessage().text();
            return text == null ? "" : text;
        } catch (Exception e) {
            throw new IllegalStateException("LangChain4j 同步调用异常: " + e.getMessage(), e);
        }
    }

    /**
     * 【学习】流式入口：SDK 回调线程推 partial → onDelta；本方法阻塞等到 complete/error/cancel。
     */
    @Override
    public void streamChat(List<LlmMessage> messages, Consumer<String> onDelta, BooleanSupplier cancelled) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        AtomicBoolean finished = new AtomicBoolean(false);

        Runnable finish = () -> {
            if (finished.compareAndSet(false, true)) {
                latch.countDown();
            }
        };

        streamingChatModel().chat(toChatMessages(messages), new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                // 【学习】取消检查：停推增量（底层 HTTP 未必瞬时硬断，但业务侧已停）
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
                throw new IllegalStateException("LangChain4j 流式调用超时");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LangChain4j 流式调用被中断", e);
        }

        Throwable error = errorRef.get();
        if (error instanceof StreamCancelledException cancelledEx) {
            throw cancelledEx;
        }
        if (error != null) {
            throw new IllegalStateException("LangChain4j 流式调用异常: " + error.getMessage(), error);
        }
        if (cancelled.getAsBoolean()) {
            throw new StreamCancelledException();
        }
    }

    private ChatModel chatModel() {
        return OpenAiChatModel.builder()
                .apiKey(llmProperties.getApiKey())
                .baseUrl(normalizeBaseUrl(llmProperties.getBaseUrl()))
                .modelName(llmProperties.getModel())
                .timeout(Duration.ofMinutes(5))
                .build();
    }

    private StreamingChatModel streamingChatModel() {
        return OpenAiStreamingChatModel.builder()
                .apiKey(llmProperties.getApiKey())
                .baseUrl(normalizeBaseUrl(llmProperties.getBaseUrl()))
                .modelName(llmProperties.getModel())
                .timeout(Duration.ofMinutes(5))
                .build();
    }

    private List<ChatMessage> toChatMessages(List<LlmMessage> messages) {
        List<ChatMessage> result = new ArrayList<>();
        for (LlmMessage message : messages) {
            String role = message.getRole() == null ? "" : message.getRole().toLowerCase();
            String content = message.getContent() == null ? "" : message.getContent();
            switch (role) {
                case "system" -> result.add(SystemMessage.from(content));
                case "assistant" -> result.add(AiMessage.from(content));
                default -> result.add(UserMessage.from(content));
            }
        }
        return result;
    }

    /**
     * LangChain4j OpenAI 客户端要求 baseUrl 指向 /v1 根路径。
     */
    private String normalizeBaseUrl(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (!base.endsWith("/v1")) {
            base = base + "/v1";
        }
        return base;
    }
}
