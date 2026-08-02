package com.winston.ailegaladvisor.modules.user.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户对外响应（不返回密码）。
 */
@Data
public class UserResponse {

    private Long id;
    private String username;
    private String nickname;
    private Integer status;
    private String role;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
