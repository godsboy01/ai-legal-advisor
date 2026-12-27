-- 存量库：chat_message 增加本轮法规引用 JSON（新环境直接执行 schema.sql 即可，无需本脚本）
-- 用法：mysql -uroot -p ai_legal_advisor < src/main/resources/db/schema_v9_chat_message_citations.sql

USE ai_legal_advisor;

ALTER TABLE chat_message
    ADD COLUMN citations_json MEDIUMTEXT DEFAULT NULL COMMENT '助手消息本轮法规引用 JSON（id/title/source/content）' AFTER content;
