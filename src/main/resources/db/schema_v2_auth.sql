-- Iter-1：为已有库补充认证字段（可重复执行需按报错忽略已存在列）
USE ai_legal_advisor;

ALTER TABLE sys_user
    MODIFY COLUMN password VARCHAR(255) NOT NULL COMMENT '密码（BCrypt）';

ALTER TABLE sys_user
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0禁用' AFTER nickname;

ALTER TABLE sys_user
    ADD COLUMN role VARCHAR(32) NOT NULL DEFAULT 'USER' COMMENT '角色' AFTER status;
