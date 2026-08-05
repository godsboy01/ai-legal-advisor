package com.winston.ailegaladvisor.common.security;

import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户工具。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUserDetails requireLoginUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUserDetails user)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return user;
    }

    /** 要求当前用户为 ADMIN。 */
    public static LoginUserDetails requireAdmin() {
        LoginUserDetails user = requireLoginUser();
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "需要管理员权限");
        }
        return user;
    }
}
