package com.winston.ailegaladvisor.modules.oplog.aspect;

import cn.hutool.json.JSONUtil;
import com.winston.ailegaladvisor.common.mdc.MdcKeys;
import com.winston.ailegaladvisor.modules.auth.dto.LoginRequest;
import com.winston.ailegaladvisor.modules.auth.dto.RegisterRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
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
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 操作日志切面：记录标注了 {@link OpLog} 的接口调用。
 * <p>
 * 【学习·波次 C】对话 content 只存前 200 字摘要；params 附带 traceId 便于与应用日志串联。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OpLogAspect {

    private static final int MAX_PARAM_LEN = 2000;
    private static final int CONTENT_SUMMARY_LEN = 200;
    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("(?i)(\"password\"\\s*:\\s*\")([^\"]*)(\")");
    private static final Pattern API_KEY_PATTERN =
            Pattern.compile("(?i)(\"apiKey\"\\s*:\\s*\")([^\"]*)(\")");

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
        } else {
            String traceId = MDC.get(MdcKeys.TRACE_ID);
            if (traceId != null) {
                record.setRequestParams("traceId=" + traceId);
            }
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
            return withTraceId(null);
        }
        List<Object> printable = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null
                    || arg instanceof HttpServletRequest
                    || arg instanceof MultipartFile
                    || arg instanceof LoginUserDetails) {
                continue;
            }
            // 【学习·波次 C】对话正文只落摘要，避免完整咨询内容进操作日志
            if (arg instanceof SendMessageRequest sendMessageRequest) {
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("content", summarizeContent(sendMessageRequest.getContent()));
                printable.add(summary);
                continue;
            }
            printable.add(arg);
        }
        if (printable.isEmpty()) {
            return withTraceId(null);
        }
        try {
            String json = printable.size() == 1
                    ? JSONUtil.toJsonStr(printable.get(0))
                    : JSONUtil.toJsonStr(printable);
            return withTraceId(json);
        } catch (Exception ex) {
            return withTraceId(String.valueOf(printable));
        }
    }

    private String withTraceId(String json) {
        String traceId = MDC.get(MdcKeys.TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            return json;
        }
        if (json == null || json.isBlank()) {
            return "{\"traceId\":\"" + traceId + "\"}";
        }
        if (json.startsWith("{") && json.endsWith("}")) {
            return "{\"traceId\":\"" + traceId + "\"," + json.substring(1);
        }
        return "{\"traceId\":\"" + traceId + "\",\"payload\":" + json + "}";
    }

    private String summarizeContent(String content) {
        if (content == null) {
            return null;
        }
        String trimmed = content.trim();
        if (trimmed.length() <= CONTENT_SUMMARY_LEN) {
            return trimmed;
        }
        return trimmed.substring(0, CONTENT_SUMMARY_LEN) + "...";
    }

    private String maskSensitive(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        String masked = PASSWORD_PATTERN.matcher(json).replaceAll("$1***$3");
        return API_KEY_PATTERN.matcher(masked).replaceAll("$1***$3");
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
