package com.winston.ailegaladvisor.modules.knowledge.dto;

import lombok.Data;

@Data
public class LawChunkResponse {
    private Long id;
    private Integer chunkIndex;
    private String title;
    private String source;
    private String content;
    private String articleNo;
    private String chapterPath;
    private String chunkKind;
}
