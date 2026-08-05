package com.winston.ailegaladvisor.modules.llmconfig.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LlmProviderResponse {
    private Long id;
    private String code;
    private String name;
    private String vendor;
    private String vendorLabel;
    private String baseUrl;
    /** 脱敏 Key，从不返回明文 */
    private String apiKeyMasked;
    private String model;
    private Boolean enabled;
    private Boolean isDefault;
    private Integer sortOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
