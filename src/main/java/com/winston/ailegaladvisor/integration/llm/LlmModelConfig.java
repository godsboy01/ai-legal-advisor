package com.winston.ailegaladvisor.integration.llm;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * LangChain4j 模型 Bean 配置。
 * <p>
 * 【学习·波次 B】禁止在每次请求里 OpenAiXxx.builder().build()；
 * 进程内只初始化一次，连接与客户端可复用，省延迟也省资源。
 */
@Slf4j
@Configuration
public class LlmModelConfig {

    @Bean
    public LlmModelBeans llmModelBeans(LlmProperties llmProperties) {
        if (!llmProperties.hasApiKey()) {
            log.info("未配置 app.llm.api-key，跳过 OpenAI 兼容模型单例（将使用 Mock）");
            return LlmModelBeans.absent();
        }

        String baseUrl = normalizeBaseUrl(llmProperties.getBaseUrl());
        Integer maxTokens = llmProperties.getMaxTokens();

        ChatModel chatModel = OpenAiChatModel.builder()
                .httpClientBuilder(OpenAiCompatClientFactory.http11ClientBuilder())
                .apiKey(llmProperties.getApiKey())
                .baseUrl(baseUrl)
                .modelName(llmProperties.getModel())
                .maxTokens(maxTokens)
                .timeout(Duration.ofMinutes(5))
                .build();

        StreamingChatModel streamingChatModel = OpenAiStreamingChatModel.builder()
                .httpClientBuilder(OpenAiCompatClientFactory.http11ClientBuilder())
                .apiKey(llmProperties.getApiKey())
                .baseUrl(baseUrl)
                .modelName(llmProperties.getModel())
                .maxTokens(maxTokens)
                .timeout(Duration.ofMinutes(5))
                .build();

        log.info("【学习】LLM Model 单例初始化完成 model={} baseUrl={} maxTokens={}",
                llmProperties.getModel(), baseUrl, maxTokens);
        return new LlmModelBeans(chatModel, streamingChatModel);
    }

    /**
     * LangChain4j OpenAI 客户端要求 baseUrl 指向 /v1 根路径。
     */
    public static String normalizeBaseUrl(String baseUrl) {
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
