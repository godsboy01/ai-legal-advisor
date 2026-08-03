package com.winston.ailegaladvisor.common.ratelimit;

import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.config.RateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 业务限流门面：流式对话按用户、认证按 IP。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitService {

    private static final long ONE_MINUTE_MS = 60_000L;

    private final RateLimitProperties properties;
    private final SlidingWindowRateLimiter rateLimiter;

    public void checkStreamAllowed(Long userId) {
        if (!properties.isEnabled() || userId == null) {
            return;
        }
        String key = "stream:user:" + userId;
        boolean ok = rateLimiter.tryAcquire(key, properties.getStreamPerUserPerMinute(), ONE_MINUTE_MS);
        if (!ok) {
            log.warn("流式限流触发 userId={} limit={}/min", userId, properties.getStreamPerUserPerMinute());
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(), "请求过于频繁，请稍后再试");
        }
    }

    public void checkAuthAllowed() {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = resolveClientIp();
        String key = "auth:ip:" + ip;
        boolean ok = rateLimiter.tryAcquire(key, properties.getAuthPerIpPerMinute(), ONE_MINUTE_MS);
        if (!ok) {
            log.warn("认证限流触发 ip={} limit={}/min", ip, properties.getAuthPerIpPerMinute());
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(), "请求过于频繁，请稍后再试");
        }
    }

    private String resolveClientIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "unknown";
        }
        HttpServletRequest request = attrs.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }
}
