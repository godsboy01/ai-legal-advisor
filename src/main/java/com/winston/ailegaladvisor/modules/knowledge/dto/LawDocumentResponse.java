package com.winston.ailegaladvisor.modules.knowledge.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class LawDocumentResponse {
    private Long id;
    private String title;
    private String category;
    private String categoryLabel;
    private String originalName;
    private String contentType;
    private Long sizeBytes;
    private Integer chunkCount;
    private String status;
    private String errorMsg;
    private LocalDateTime createdAt;
    private List<LawChunkResponse> chunks;
}
