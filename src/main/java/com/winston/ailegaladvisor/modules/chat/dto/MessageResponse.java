package com.winston.ailegaladvisor.modules.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class MessageResponse {

    private Long id;
    private Long sessionId;
    private String role;
    private String content;
    private String status;
    private LocalDateTime createdAt;
    private List<CitationResponse> citations;
}
