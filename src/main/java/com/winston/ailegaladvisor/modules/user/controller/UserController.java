package com.winston.ailegaladvisor.modules.user.controller;

import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.user.dto.UserCreateRequest;
import com.winston.ailegaladvisor.modules.user.dto.UserResponse;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.modules.user.service.UserService;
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

import java.util.List;

/**
 * 用户接口（脚手架联调）。
 */
@Tag(name = "用户")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @OpLog(module = "人员管理", action = "用户列表", recordParams = false)
    @Operation(summary = "用户列表")
    @GetMapping
    public Result<List<UserResponse>> list() {
        SecurityUtils.requireAdmin();
        return Result.ok(userService.listUsers());
    }

    @OpLog(module = "人员管理", action = "创建用户")
    @Operation(summary = "创建用户")
    @PostMapping
    public Result<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        SecurityUtils.requireAdmin();
        return Result.ok(userService.createUser(request));
    }
}
