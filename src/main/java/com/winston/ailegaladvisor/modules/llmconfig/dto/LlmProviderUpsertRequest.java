package com.winston.ailegaladvisor.modules.llmconfig.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LlmProviderUpsertRequest {

    @NotBlank(message = "编码不能为空")
    @Size(max = 64)
    private String code;

    @NotBlank(message = "名称不能为空")
    @Size(max = 128)
    private String name;

    @NotBlank(message = "厂商不能为空")
    @Size(max = 32)
    private String vendor;

    @NotBlank(message = "baseUrl 不能为空")
    @Size(max = 512)
    private String baseUrl;

    /** 新建必填；更新时留空表示不修改 */
    @Size(max = 512)
    private String apiKey;

    @NotBlank(message = "模型名不能为空")
    @Size(max = 128)
    private String model;

    private Boolean enabled = true;

    private Boolean isDefault = false;

    private Integer sortOrder = 0;
}
