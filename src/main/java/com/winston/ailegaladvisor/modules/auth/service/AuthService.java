package com.winston.ailegaladvisor.modules.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.modules.auth.dto.LoginRequest;
import com.winston.ailegaladvisor.modules.auth.dto.LoginResponse;
import com.winston.ailegaladvisor.modules.auth.dto.RegisterRequest;
import com.winston.ailegaladvisor.modules.user.dto.UserResponse;
import com.winston.ailegaladvisor.modules.user.entity.User;
import com.winston.ailegaladvisor.modules.user.mapper.UserMapper;
import com.winston.ailegaladvisor.security.JwtService;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 注册 / 登录业务：校验用户名、BCrypt 存密、签发 JWT。
 * 兼容早期明文密码：首次正确登录后升级为 BCrypt。不处理 HTTP 映射。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public UserResponse register(RegisterRequest request) {
        Long count = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, request.getUsername()));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "用户名已存在");
        }

        LocalDateTime now = LocalDateTime.now();
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(StringUtils.hasText(request.getNickname())
                ? request.getNickname()
                : request.getUsername());
        user.setStatus(1);
        user.setRole("USER");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        return toResponse(user);
    }

    public LoginResponse login(LoginRequest request) {
        migrateLegacyPlainPasswordIfNeeded(request.getUsername(), request.getPassword());
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
            LoginUserDetails principal = (LoginUserDetails) authentication.getPrincipal();
            String token = jwtService.generateToken(principal.getId(), principal.getUsername(), principal.getRole());
            return new LoginResponse(token, "Bearer", toResponse(principal));
        } catch (BadCredentialsException ex) {
            // 【学习】失败统一说「用户名或密码错误」，避免暴露账号是否存在
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "用户名或密码错误");
        } catch (DisabledException ex) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "账号已被禁用");
        }
    }

    public UserResponse currentUser(LoginUserDetails principal) {
        return toResponse(principal);
    }

    /**
     * 兼容 Iter-0 阶段写入的明文密码：首次正确登录后升级为 BCrypt。
     */
    private void migrateLegacyPlainPasswordIfNeeded(String username, String rawPassword) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || user.getPassword() == null) {
            return;
        }
        String stored = user.getPassword();
        boolean bcrypt = stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$");
        if (!bcrypt && stored.equals(rawPassword)) {
            user.setPassword(passwordEncoder.encode(rawPassword));
            user.setUpdatedAt(LocalDateTime.now());
            if (user.getStatus() == null) {
                user.setStatus(1);
            }
            if (!StringUtils.hasText(user.getRole())) {
                user.setRole("USER");
            }
            userMapper.updateById(user);
        }
    }

    private UserResponse toResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setUsername(user.getUsername());
        response.setNickname(user.getNickname());
        response.setStatus(user.getStatus());
        response.setRole(user.getRole());
        response.setCreatedAt(user.getCreatedAt());
        response.setUpdatedAt(user.getUpdatedAt());
        return response;
    }

    private UserResponse toResponse(LoginUserDetails principal) {
        UserResponse response = new UserResponse();
        response.setId(principal.getId());
        response.setUsername(principal.getUsername());
        response.setNickname(principal.getNickname());
        response.setStatus(principal.isEnabled() ? 1 : 0);
        response.setRole(principal.getRole());
        return response;
    }
}
