-- =============================================================================
-- AiLegalAdvisor 全量建库建表（新环境直接执行本文件即可）
-- 汇总自：schema_v2～v9 演进结果；表结构为当前最新形态。
--
-- 用法：
--   mysql -uroot -p < src/main/resources/db/schema.sql
--
-- 存量库请勿盲跑 DROP；若旧 law_chunk 缺法条元数据列，执行：
--   schema_v8_law_chunk_article.sql
-- 若 chat_message 缺 citations_json，执行：
--   schema_v9_chat_message_citations.sql
-- =============================================================================

CREATE DATABASE IF NOT EXISTS ai_legal_advisor
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE ai_legal_advisor;

-- -----------------------------------------------------------------------------
-- 1. 系统用户（认证 / 角色）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username    VARCHAR(64)  NOT NULL COMMENT '用户名',
    password    VARCHAR(255) NOT NULL COMMENT '密码（BCrypt）',
    nickname    VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
    role        VARCHAR(32)  NOT NULL DEFAULT 'USER' COMMENT '角色 USER/ADMIN',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

-- -----------------------------------------------------------------------------
-- 2. 咨询会话 / 消息
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_session (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '用户ID',
    title       VARCHAR(128) NOT NULL DEFAULT '新会话' COMMENT '会话标题',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_chat_session_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='咨询会话';

CREATE TABLE IF NOT EXISTS chat_message (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_id  BIGINT       NOT NULL COMMENT '会话ID',
    role           VARCHAR(32)  NOT NULL COMMENT 'user/assistant/system',
    content        MEDIUMTEXT   NOT NULL COMMENT '消息内容',
    citations_json MEDIUMTEXT            DEFAULT NULL COMMENT '助手消息本轮法规引用 JSON（id/title/source/content）',
    status         VARCHAR(32)  NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_chat_message_session_id (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话消息';

-- -----------------------------------------------------------------------------
-- 3. 操作日志
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_operation_log (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id        BIGINT                 DEFAULT NULL COMMENT '用户ID（未登录可为空）',
    username       VARCHAR(64)            DEFAULT NULL COMMENT '用户名',
    module         VARCHAR(64)   NOT NULL COMMENT '业务模块',
    action         VARCHAR(128)  NOT NULL COMMENT '操作描述',
    method         VARCHAR(16)            DEFAULT NULL COMMENT 'HTTP 方法',
    path           VARCHAR(255)           DEFAULT NULL COMMENT '请求路径',
    ip             VARCHAR(64)            DEFAULT NULL COMMENT '客户端 IP',
    request_params TEXT                   DEFAULT NULL COMMENT '请求参数（脱敏）',
    success        TINYINT       NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    error_msg      VARCHAR(512)           DEFAULT NULL COMMENT '失败信息',
    cost_ms        BIGINT                 DEFAULT NULL COMMENT '耗时毫秒',
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_oplog_user_id (user_id),
    KEY idx_oplog_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作日志';

-- -----------------------------------------------------------------------------
-- 4. 用户上传材料（对话附件）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_file (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id       BIGINT        NOT NULL COMMENT '归属用户',
    session_id    BIGINT                 DEFAULT NULL COMMENT '可选挂接会话',
    original_name VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type  VARCHAR(128)  NOT NULL COMMENT 'MIME',
    size_bytes    BIGINT        NOT NULL COMMENT '字节大小',
    storage_key   VARCHAR(512)  NOT NULL COMMENT '存储键（本地相对路径或 OSS object key）',
    status        VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DELETED',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_file_user_id (user_id),
    KEY idx_user_file_session_id (session_id),
    UNIQUE KEY uk_user_file_storage_key (storage_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户上传材料';

-- -----------------------------------------------------------------------------
-- 5. 法律文献知识库 + 切片（含 P1 法条元数据）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS law_document (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id       BIGINT        NOT NULL COMMENT '上传人',
    title         VARCHAR(255)  NOT NULL COMMENT '文献标题',
    category      VARCHAR(64)   NOT NULL COMMENT '分类编码',
    original_name VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type  VARCHAR(128)  NOT NULL COMMENT 'MIME',
    size_bytes    BIGINT        NOT NULL DEFAULT 0 COMMENT '字节大小',
    storage_key   VARCHAR(512)  NOT NULL COMMENT '存储键',
    chunk_count   INT           NOT NULL DEFAULT 0 COMMENT '切片数',
    status        VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/FAILED/DELETED',
    error_msg     VARCHAR(512)           DEFAULT NULL COMMENT '失败原因',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_law_document_category (category),
    KEY idx_law_document_user_id (user_id),
    KEY idx_law_document_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='法律文献';

CREATE TABLE IF NOT EXISTS law_chunk (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    document_id  BIGINT        NOT NULL COMMENT '文献ID',
    chunk_index  INT           NOT NULL COMMENT '切片序号',
    title        VARCHAR(255)  NOT NULL COMMENT '展示标题',
    source       VARCHAR(512)  NOT NULL COMMENT '来源说明',
    content      MEDIUMTEXT    NOT NULL COMMENT '切片正文',
    article_no   VARCHAR(64)            DEFAULT NULL COMMENT '法条号，如第一千二百五十九条',
    chapter_path VARCHAR(255)           DEFAULT NULL COMMENT '编/章/节路径',
    chunk_kind   VARCHAR(32)   NOT NULL DEFAULT 'WINDOW' COMMENT 'ARTICLE/ARTICLE_PART/WINDOW',
    status       VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DELETED',
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_law_chunk_document_id (document_id),
    KEY idx_law_chunk_status (status),
    KEY idx_law_chunk_article_no (article_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='法律文献切片';

-- -----------------------------------------------------------------------------
-- 6. LLM 工作台（全局厂商 + 用户偏好预留）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS llm_provider (
    id          BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    code        VARCHAR(64)    NOT NULL COMMENT '唯一编码',
    name        VARCHAR(128)   NOT NULL COMMENT '展示名称',
    vendor      VARCHAR(32)    NOT NULL COMMENT 'DEEPSEEK/QWEN/MOONSHOT/OPENAI/CUSTOM',
    base_url    VARCHAR(512)   NOT NULL COMMENT 'OpenAI 兼容根地址（不含或含 /v1）',
    api_key_enc TEXT           NOT NULL COMMENT 'AES 加密后的 API Key',
    model       VARCHAR(128)   NOT NULL COMMENT '模型名',
    enabled     TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '是否启用',
    is_default  TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否默认',
    sort_order  INT            NOT NULL DEFAULT 0 COMMENT '排序，越小越靠前',
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_llm_provider_code (code),
    KEY idx_llm_provider_enabled (enabled),
    KEY idx_llm_provider_default (is_default)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='全局 LLM 厂商配置';

CREATE TABLE IF NOT EXISTS user_llm_preference (
    id          BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT         NOT NULL COMMENT '用户 ID',
    provider_id BIGINT         NOT NULL COMMENT 'llm_provider.id',
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_llm_preference_user (user_id),
    KEY idx_user_llm_preference_provider (provider_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户默认模型偏好（Phase B 预留）';
