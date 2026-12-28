package com.winston.ailegaladvisor.modules.llmconfig.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class LlmPreferenceUpsertRequest {

    @NotNull(message = "请选择模型")
    private Long providerId;
}
