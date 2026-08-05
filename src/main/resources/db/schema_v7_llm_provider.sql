USE ai_legal_advisor;

-- 全局 LLM 厂商配置（管理员工作台维护；OpenAI 兼容协议）
CREATE TABLE IF NOT EXISTS llm_provider (
    id              BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    code            VARCHAR(64)    NOT NULL COMMENT '唯一编码',
    name            VARCHAR(128)   NOT NULL COMMENT '展示名称',
    vendor          VARCHAR(32)    NOT NULL COMMENT 'DEEPSEEK/QWEN/MOONSHOT/OPENAI/CUSTOM',
    base_url        VARCHAR(512)   NOT NULL COMMENT 'OpenAI 兼容根地址（不含或含 /v1）',
    api_key_enc     TEXT           NOT NULL COMMENT 'AES 加密后的 API Key',
    model           VARCHAR(128)   NOT NULL COMMENT '模型名',
    enabled         TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '是否启用',
    is_default      TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否默认',
    sort_order      INT            NOT NULL DEFAULT 0 COMMENT '排序，越小越靠前',
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_llm_provider_code (code),
    KEY idx_llm_provider_enabled (enabled),
    KEY idx_llm_provider_default (is_default)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='全局 LLM 厂商配置';

-- Phase B 预留：用户默认选用的全局 provider（本期不接业务）
CREATE TABLE IF NOT EXISTS user_llm_preference (
    id              BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id         BIGINT         NOT NULL COMMENT '用户 ID',
    provider_id     BIGINT         NOT NULL COMMENT 'llm_provider.id',
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_llm_preference_user (user_id),
    KEY idx_user_llm_preference_provider (provider_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户默认模型偏好（Phase B）';
