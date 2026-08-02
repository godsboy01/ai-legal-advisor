package com.winston.ailegaladvisor.modules.auth.dto;

import com.winston.ailegaladvisor.modules.user.dto.UserResponse;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 登录成功响应。
 */
@Data
@AllArgsConstructor
public class LoginResponse {

    private String token;
    private String tokenType;
    private UserResponse user;
}
