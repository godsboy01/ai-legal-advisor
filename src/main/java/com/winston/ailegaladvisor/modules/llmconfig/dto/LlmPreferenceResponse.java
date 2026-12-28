package com.winston.ailegaladvisor.modules.llmconfig.dto;

import lombok.Data;

@Data
public class LlmPreferenceResponse {

    /** 未设置时为 null，前端回落到服务端默认模型 */
    private Long providerId;
}
