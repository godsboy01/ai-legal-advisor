package com.winston.ailegaladvisor.modules.auth.controller;

import com.winston.ailegaladvisor.common.ratelimit.RateLimitService;
import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.modules.auth.dto.LoginRequest;
import com.winston.ailegaladvisor.modules.auth.dto.LoginResponse;
import com.winston.ailegaladvisor.modules.auth.dto.RegisterRequest;
import com.winston.ailegaladvisor.modules.auth.service.AuthService;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.modules.user.dto.UserResponse;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口：注册、登录、查询当前用户。
 * 注册和登录按 IP 限流；业务落在 AuthService，本类只接参、限流并返回 Result。
 */
@Tag(name = "认证")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;

    @OpLog(module = "认证", action = "注册")
    @Operation(summary = "注册")
    @PostMapping("/register")
    public Result<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        // 【学习·波次 C】按 IP 限流，降低撞库/刷注册风险
        rateLimitService.checkAuthAllowed();
        return Result.ok(authService.register(request));
    }

    @OpLog(module = "认证", action = "登录")
    @Operation(summary = "登录")
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        // 【学习】登录与注册共用 IP 限流；撞库通常打登录口，不能只拦注册
        rateLimitService.checkAuthAllowed();
        return Result.ok(authService.login(request));
    }

    @OpLog(module = "认证", action = "查询当前用户", recordParams = false)
    @Operation(summary = "当前用户", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/me")
    public Result<UserResponse> me() {
        LoginUserDetails principal = SecurityUtils.requireLoginUser();
        return Result.ok(authService.currentUser(principal));
    }
}
