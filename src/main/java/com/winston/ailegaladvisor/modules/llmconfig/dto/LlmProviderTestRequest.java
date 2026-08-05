package com.winston.ailegaladvisor.modules.llmconfig.dto;

import lombok.Data;

/**
 * 连通性测试：可传临时参数，或只传已保存的 providerId。
 */
@Data
public class LlmProviderTestRequest {
    private Long providerId;
    private String baseUrl;
    private String apiKey;
    private String model;
}
