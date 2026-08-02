CREATE DATABASE IF NOT EXISTS ai_legal_advisor
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE ai_legal_advisor;

CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username    VARCHAR(64)  NOT NULL COMMENT '用户名',
    password    VARCHAR(255) NOT NULL COMMENT '密码（BCrypt）',
    nickname    VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
    role        VARCHAR(32)  NOT NULL DEFAULT 'USER' COMMENT '角色',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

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
    role        VARCHAR(32)  NOT NULL COMMENT 'user/assistant/system',
    content     MEDIUMTEXT   NOT NULL COMMENT '消息内容',
    status      VARCHAR(32)  NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_chat_message_session_id (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话消息';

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
