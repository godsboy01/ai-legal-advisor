package com.winston.ailegaladvisor.security;

import com.winston.ailegaladvisor.common.mdc.MdcKeys;
import com.winston.ailegaladvisor.common.mdc.MdcUtils;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 从 Authorization Bearer 中解析 JWT 并写入安全上下文。
 * Token 无效时清空上下文后继续过滤链，不在这里直接写 401 响应。
 * <p>
 * 【学习·波次 C】认证成功后写入 MDC userId，便于日志按用户检索。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Long userId = jwtService.getUserId(token);
                if (SecurityContextHolder.getContext().getAuthentication() == null) {
                    LoginUserDetails principal = userDetailsService.loadById(userId);
                    if (principal.isEnabled()) {
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(
                                        principal, null, principal.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        MdcUtils.putUserId(principal.getId());
                    }
                }
            } catch (JwtException | IllegalArgumentException | org.springframework.security.core.userdetails.UsernameNotFoundException ignored) {
                // 【学习】Token 无效时清空上下文后继续过滤链，由后续 authenticated 规则给出 401
                SecurityContextHolder.clearContext();
                MDC.remove(MdcKeys.USER_ID);
            }
        }
        filterChain.doFilter(request, response);
    }
}
