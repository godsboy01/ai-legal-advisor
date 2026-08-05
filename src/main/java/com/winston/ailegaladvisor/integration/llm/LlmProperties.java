package com.winston.ailegaladvisor.integration.llm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * LLM 配置。
 * <p>
 * 【学习·波次 B】除连接参数外，增加输入上限 / 历史窗口 / 上下文字符预算 / 输出 maxTokens。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {

    private String baseUrl = "https://api.deepseek.com";
    private String apiKey = "";
    private String model = "deepseek-chat";
    private String systemPrompt = "";

    /**
     * API Key 落库加密密钥；未配时回落 JWT secret（学习项目），生产建议独立 LLM_CRYPTO_KEY。
     */
    private String cryptoKey = "";

    /** 单条用户输入最大字符数（超限 400） */
    private int maxUserChars = 8000;
    /** 历史消息条数窗口（SUCCESS） */
    private int maxHistoryMessages = 20;
    /** 送入模型的上下文总字符预算（超出则丢最旧） */
    private int maxContextChars = 16000;
    /** 模型输出上限（DeepSeek / OpenAI 兼容 max_tokens） */
    private int maxTokens = 2048;

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
