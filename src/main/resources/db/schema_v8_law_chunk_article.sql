-- 存量库：为 law_chunk 补齐 P1 法条元数据列（新环境直接执行 schema.sql 即可，无需本脚本）
-- 用法：mysql -uroot -p ai_legal_advisor < src/main/resources/db/schema_v8_law_chunk_article.sql

USE ai_legal_advisor;

ALTER TABLE law_chunk
    ADD COLUMN article_no VARCHAR(64) DEFAULT NULL COMMENT '法条号，如第一千二百五十九条' AFTER content,
    ADD COLUMN chapter_path VARCHAR(255) DEFAULT NULL COMMENT '编/章/节路径' AFTER article_no,
    ADD COLUMN chunk_kind VARCHAR(32) NOT NULL DEFAULT 'WINDOW' COMMENT 'ARTICLE/ARTICLE_PART/WINDOW' AFTER chapter_path,
    ADD KEY idx_law_chunk_article_no (article_no);
