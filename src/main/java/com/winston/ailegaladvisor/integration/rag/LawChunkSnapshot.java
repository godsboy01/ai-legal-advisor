package com.winston.ailegaladvisor.integration.rag;

import lombok.Data;

/**
 * 集成层可见的知识切片快照。
 */
@Data
public class LawChunkSnapshot {

    private Long id;
    private Long documentId;
    private Integer chunkIndex;
    private String title;
    private String source;
    private String content;
    private String articleNo;
    private String chapterPath;
    private String chunkKind;
}
