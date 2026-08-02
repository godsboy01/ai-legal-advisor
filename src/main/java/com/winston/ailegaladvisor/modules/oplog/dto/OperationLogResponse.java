package com.winston.ailegaladvisor.modules.oplog.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志响应。
 */
@Data
public class OperationLogResponse {

    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String method;
    private String path;
    private String ip;
    private String requestParams;
    private Integer success;
    private String errorMsg;
    private Long costMs;
    private LocalDateTime createdAt;
}
