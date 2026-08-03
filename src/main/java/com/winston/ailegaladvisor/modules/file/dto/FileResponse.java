package com.winston.ailegaladvisor.modules.file.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件元数据响应。
 */
@Data
public class FileResponse {

    private Long id;
    private Long sessionId;
    private String originalName;
    private String contentType;
    private Long sizeBytes;
    private LocalDateTime createdAt;
}
