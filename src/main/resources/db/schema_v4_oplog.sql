USE ai_legal_advisor;

CREATE TABLE IF NOT EXISTS sys_operation_log (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id       BIGINT                 DEFAULT NULL COMMENT '用户ID（未登录可为空）',
    username      VARCHAR(64)            DEFAULT NULL COMMENT '用户名',
    module        VARCHAR(64)   NOT NULL COMMENT '业务模块',
    action        VARCHAR(128)  NOT NULL COMMENT '操作描述',
    method        VARCHAR(16)            DEFAULT NULL COMMENT 'HTTP 方法',
    path          VARCHAR(255)           DEFAULT NULL COMMENT '请求路径',
    ip            VARCHAR(64)            DEFAULT NULL COMMENT '客户端 IP',
    request_params TEXT                  DEFAULT NULL COMMENT '请求参数（脱敏）',
    success       TINYINT       NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    error_msg     VARCHAR(512)           DEFAULT NULL COMMENT '失败信息',
    cost_ms       BIGINT                 DEFAULT NULL COMMENT '耗时毫秒',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_oplog_user_id (user_id),
    KEY idx_oplog_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作日志';
