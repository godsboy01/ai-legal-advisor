package com.winston.ailegaladvisor.integration.llm;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 集成层可见的 LLM 配置快照，不含业务实体类型。
 */
@Data
public class LlmProviderSnapshot {

    private Long id;
    private String name;
    private String vendor;
    private String baseUrl;
    private String apiKeyEnc;
    private String model;
    private Boolean enabled;
    private Boolean isDefault;
    private Integer sortOrder;
    private LocalDateTime updatedAt;
}
