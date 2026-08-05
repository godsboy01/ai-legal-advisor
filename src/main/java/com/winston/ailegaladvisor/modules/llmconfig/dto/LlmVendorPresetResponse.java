package com.winston.ailegaladvisor.modules.llmconfig.dto;

import lombok.Data;

@Data
public class LlmVendorPresetResponse {
    private String code;
    private String label;
    private String defaultBaseUrl;
    private String defaultModel;
}
