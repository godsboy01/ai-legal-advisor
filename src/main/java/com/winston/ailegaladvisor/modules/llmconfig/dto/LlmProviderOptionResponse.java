package com.winston.ailegaladvisor.modules.llmconfig.dto;

import lombok.Data;

/**
 * 聊天页可选模型（无 Key）。
 */
@Data
public class LlmProviderOptionResponse {
    private Long id;
    private String name;
    private String vendor;
    private String vendorLabel;
    private String model;
    private Boolean isDefault;
    /** true 表示来自 yml 兜底，无数据库 id */
    private Boolean fallback;
}
