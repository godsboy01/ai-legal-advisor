package com.winston.ailegaladvisor.modules.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SessionResponse {

    private Long id;
    private String title;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
