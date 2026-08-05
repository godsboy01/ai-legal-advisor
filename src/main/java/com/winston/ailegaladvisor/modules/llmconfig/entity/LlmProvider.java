package com.winston.ailegaladvisor.modules.llmconfig.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 全局 LLM 厂商配置。
 */
@Data
@TableName("llm_provider")
public class LlmProvider {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String vendor;

    @TableField("base_url")
    private String baseUrl;

    @TableField("api_key_enc")
    private String apiKeyEnc;

    private String model;

    private Boolean enabled;

    @TableField("is_default")
    private Boolean isDefault;

    @TableField("sort_order")
    private Integer sortOrder;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
