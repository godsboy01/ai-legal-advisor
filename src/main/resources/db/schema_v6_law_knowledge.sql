USE ai_legal_advisor;

-- 法律文献（知识库，分类上传后切片供 RAG 引用）
CREATE TABLE IF NOT EXISTS law_document (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id         BIGINT        NOT NULL COMMENT '上传人',
    title           VARCHAR(255)  NOT NULL COMMENT '文献标题',
    category        VARCHAR(64)   NOT NULL COMMENT '分类编码',
    original_name   VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type    VARCHAR(128)  NOT NULL COMMENT 'MIME',
    size_bytes      BIGINT        NOT NULL DEFAULT 0 COMMENT '字节大小',
    storage_key     VARCHAR(512)  NOT NULL COMMENT '存储键',
    chunk_count     INT           NOT NULL DEFAULT 0 COMMENT '切片数',
    status          VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/FAILED/DELETED',
    error_msg       VARCHAR(512)  DEFAULT NULL COMMENT '失败原因',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_law_document_category (category),
    KEY idx_law_document_user_id (user_id),
    KEY idx_law_document_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='法律文献';

CREATE TABLE IF NOT EXISTS law_chunk (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    document_id     BIGINT        NOT NULL COMMENT '文献ID',
    chunk_index     INT           NOT NULL COMMENT '切片序号',
    title           VARCHAR(255)  NOT NULL COMMENT '展示标题',
    source          VARCHAR(512)  NOT NULL COMMENT '来源说明',
    content         MEDIUMTEXT    NOT NULL COMMENT '切片正文',
    status          VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DELETED',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_law_chunk_document_id (document_id),
    KEY idx_law_chunk_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='法律文献切片';
