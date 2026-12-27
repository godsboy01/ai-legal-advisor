package com.winston.ailegaladvisor.modules.llmconfig.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 预置厂商（均为 OpenAI 兼容协议）。
 */
public enum LlmVendor {

    DEEPSEEK("DeepSeek", "https://api.deepseek.com", "deepseek-chat"),
    QWEN("通义千问", "https://dashscope.aliyuncs.com/compatible-mode", "qwen-plus"),
    MOONSHOT("Moonshot", "https://api.moonshot.cn", "moonshot-v1-8k"),
    OPENAI("OpenAI", "https://api.openai.com", "gpt-4o-mini"),
    CUSTOM("自定义", "", "");

    private final String label;
    private final String defaultBaseUrl;
    private final String defaultModel;

    LlmVendor(String label, String defaultBaseUrl, String defaultModel) {
        this.label = label;
        this.defaultBaseUrl = defaultBaseUrl;
        this.defaultModel = defaultModel;
    }

    public String getCode() {
        return name();
    }

    public String getLabel() {
        return label;
    }

    public String getDefaultBaseUrl() {
        return defaultBaseUrl;
    }

    public String getDefaultModel() {
        return defaultModel;
    }

    /** 云厂商必须有真实 Key；CUSTOM 本地端点允许空 Key。 */
    public boolean requiresApiKey() {
        return this != CUSTOM;
    }

    public static Optional<LlmVendor> fromCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(v -> v.name().equalsIgnoreCase(code.trim()))
                .findFirst();
    }
}
