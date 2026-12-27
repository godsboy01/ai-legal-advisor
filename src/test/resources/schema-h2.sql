CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    username    VARCHAR(64)  NOT NULL,
    password    VARCHAR(255) NOT NULL,
    nickname    VARCHAR(64),
    status      TINYINT      NOT NULL DEFAULT 1,
    role        VARCHAR(32)  NOT NULL DEFAULT 'USER',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS chat_session (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    title       VARCHAR(128) NOT NULL DEFAULT '新会话',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS chat_message (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    session_id  BIGINT       NOT NULL,
    role           VARCHAR(32)  NOT NULL,
    content        CLOB         NOT NULL,
    citations_json CLOB,
    status         VARCHAR(32)  NOT NULL DEFAULT 'SUCCESS',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS sys_operation_log (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    user_id        BIGINT,
    username       VARCHAR(64),
    module         VARCHAR(64)   NOT NULL,
    action         VARCHAR(128)  NOT NULL,
    method         VARCHAR(16),
    path           VARCHAR(255),
    ip             VARCHAR(64),
    request_params CLOB,
    success        TINYINT       NOT NULL DEFAULT 1,
    error_msg      VARCHAR(512),
    cost_ms        BIGINT,
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS user_file (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    user_id       BIGINT        NOT NULL,
    session_id    BIGINT,
    original_name VARCHAR(255)  NOT NULL,
    content_type  VARCHAR(128)  NOT NULL,
    size_bytes    BIGINT        NOT NULL,
    storage_key   VARCHAR(512)  NOT NULL,
    status        VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE (storage_key)
);

CREATE TABLE IF NOT EXISTS law_document (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    user_id       BIGINT        NOT NULL,
    title         VARCHAR(255)  NOT NULL,
    category      VARCHAR(64)   NOT NULL,
    original_name VARCHAR(255)  NOT NULL,
    content_type  VARCHAR(128)  NOT NULL,
    size_bytes    BIGINT        NOT NULL DEFAULT 0,
    storage_key   VARCHAR(512)  NOT NULL,
    chunk_count   INT           NOT NULL DEFAULT 0,
    status        VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE',
    error_msg     VARCHAR(512),
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS law_chunk (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    document_id  BIGINT        NOT NULL,
    chunk_index  INT           NOT NULL,
    title        VARCHAR(255)  NOT NULL,
    source       VARCHAR(512)  NOT NULL,
    content      CLOB          NOT NULL,
    article_no   VARCHAR(64),
    chapter_path VARCHAR(255),
    chunk_kind   VARCHAR(32)   NOT NULL DEFAULT 'WINDOW',
    status       VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE',
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS llm_provider (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL,
    name        VARCHAR(128)   NOT NULL,
    vendor      VARCHAR(32)    NOT NULL,
    base_url    VARCHAR(512)   NOT NULL,
    api_key_enc CLOB           NOT NULL,
    model       VARCHAR(128)   NOT NULL,
    enabled     TINYINT        NOT NULL DEFAULT 1,
    is_default  TINYINT        NOT NULL DEFAULT 0,
    sort_order  INT            NOT NULL DEFAULT 0,
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS user_llm_preference (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    user_id     BIGINT         NOT NULL,
    provider_id BIGINT         NOT NULL,
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE (user_id)
);
