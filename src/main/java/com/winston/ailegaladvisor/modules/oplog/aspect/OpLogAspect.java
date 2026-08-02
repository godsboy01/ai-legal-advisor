package com.winston.ailegaladvisor.modules.oplog.aspect;

import cn.hutool.json.JSONUtil;
import com.winston.ailegaladvisor.modules.auth.dto.LoginRequest;
import com.winston.ailegaladvisor.modules.auth.dto.RegisterRequest;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.modules.oplog.entity.OperationLog;
import com.winston.ailegaladvisor.modules.oplog.service.OperationLogService;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 操作日志切面：记录标注了 {@link OpLog} 的接口调用。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OpLogAspect {

    private static final int MAX_PARAM_LEN = 2000;
    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("(?i)(\"password\"\\s*:\\s*\")([^\"]*)(\")");

    private final OperationLogService operationLogService;

    @Around("@annotation(opLog)")
    public Object around(ProceedingJoinPoint joinPoint, OpLog opLog) throws Throwable {
        long start = System.currentTimeMillis();
        OperationLog record = new OperationLog();
        record.setModule(opLog.module());
        record.setAction(opLog.action());
        record.setCreatedAt(LocalDateTime.now());
        fillRequestMeta(record);
        fillUserMeta(record, joinPoint.getArgs());
        if (opLog.recordParams()) {
            record.setRequestParams(truncate(maskSensitive(serializeArgs(joinPoint.getArgs()))));
        }

        try {
            Object result = joinPoint.proceed();
            record.setSuccess(1);
            // SSE 仅记录发起，真正推流在后台线程
            if (result instanceof SseEmitter) {
                record.setAction(opLog.action() + "（已发起）");
            }
            return result;
        } catch (Throwable ex) {
            record.setSuccess(0);
            record.setErrorMsg(truncate(ex.getMessage(), 500));
            throw ex;
        } finally {
            record.setCostMs(System.currentTimeMillis() - start);
            operationLogService.saveAsync(record);
            if (record.getSuccess() != null && record.getSuccess() == 1) {
                log.debug("操作日志: {}/{} user={} cost={}ms",
                        record.getModule(), record.getAction(), record.getUsername(), record.getCostMs());
            } else {
                log.info("操作失败: {}/{} user={} err={}",
                        record.getModule(), record.getAction(), record.getUsername(), record.getErrorMsg());
            }
        }
    }

    private void fillRequestMeta(OperationLog record) {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return;
        }
        HttpServletRequest request = attrs.getRequest();
        record.setMethod(request.getMethod());
        record.setPath(request.getRequestURI());
        record.setIp(resolveIp(request));
    }

    private void fillUserMeta(OperationLog record, Object[] args) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUserDetails user) {
            record.setUserId(user.getId());
            record.setUsername(user.getUsername());
            return;
        }
        if (args == null) {
            return;
        }
        for (Object arg : args) {
            if (arg instanceof LoginRequest loginRequest) {
                record.setUsername(loginRequest.getUsername());
                return;
            }
            if (arg instanceof RegisterRequest registerRequest) {
                record.setUsername(registerRequest.getUsername());
                return;
            }
        }
    }

    private String serializeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> printable = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null
                    || arg instanceof HttpServletRequest
                    || arg instanceof MultipartFile
                    || arg instanceof LoginUserDetails) {
                continue;
            }
            printable.add(arg);
        }
        if (printable.isEmpty()) {
            return null;
        }
        try {
            return printable.size() == 1
                    ? JSONUtil.toJsonStr(printable.get(0))
                    : JSONUtil.toJsonStr(printable);
        } catch (Exception ex) {
            return String.valueOf(printable);
        }
    }

    private String maskSensitive(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        return PASSWORD_PATTERN.matcher(json).replaceAll("$1***$3");
    }

    private String truncate(String text) {
        return truncate(text, MAX_PARAM_LEN);
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }

    private String resolveIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
