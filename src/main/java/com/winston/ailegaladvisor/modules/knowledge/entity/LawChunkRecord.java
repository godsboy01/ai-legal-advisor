package com.winston.ailegaladvisor.modules.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 法律文献切片（入库后供 RAG 检索引用）。
 */
@Data
@TableName("law_chunk")
public class LawChunkRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("document_id")
    private Long documentId;

    @TableField("chunk_index")
    private Integer chunkIndex;

    private String title;

    private String source;

    private String content;

    /** 法条号，如「第七百零三条」 */
    @TableField("article_no")
    private String articleNo;

    /** 编/章/节路径 */
    @TableField("chapter_path")
    private String chapterPath;

    /** ARTICLE / ARTICLE_PART / WINDOW */
    @TableField("chunk_kind")
    private String chunkKind;

    private String status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
