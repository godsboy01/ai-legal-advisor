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

    private String status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
