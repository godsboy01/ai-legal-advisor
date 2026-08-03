USE ai_legal_advisor;

-- Iter-4：用户材料元数据（字节在本地 uploads/ 或后续 OSS）
CREATE TABLE IF NOT EXISTS user_file (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id         BIGINT        NOT NULL COMMENT '归属用户',
    session_id      BIGINT        DEFAULT NULL COMMENT '可选挂接会话',
    original_name   VARCHAR(255)  NOT NULL COMMENT '原始文件名',
    content_type    VARCHAR(128)  NOT NULL COMMENT 'MIME',
    size_bytes      BIGINT        NOT NULL COMMENT '字节大小',
    storage_key     VARCHAR(512)  NOT NULL COMMENT '存储键（本地相对路径或 OSS object key）',
    status          VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DELETED',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_file_user_id (user_id),
    KEY idx_user_file_session_id (session_id),
    UNIQUE KEY uk_user_file_storage_key (storage_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户上传材料';
