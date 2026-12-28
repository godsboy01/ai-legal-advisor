package com.winston.ailegaladvisor.modules.chat.controller;

import com.winston.ailegaladvisor.common.mdc.MdcKeys;
import com.winston.ailegaladvisor.common.mdc.MdcUtils;
import com.winston.ailegaladvisor.common.ratelimit.RateLimitService;
import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionCreateRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionResponse;
import com.winston.ailegaladvisor.modules.chat.service.ChatService;
import com.winston.ailegaladvisor.modules.chat.service.SessionDeletionService;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 咨询会话 HTTP 接口。
 *
 * 【学习·和打字机相关的两个入口】
 * - POST /{id}/messages/stream  → 返回 SseEmitter（短连接流式）
 * - POST /{id}/messages/cancel  → 置取消标记（停止推送）
 * 历史列表仍走 GET /{id}/messages，与流式连接无关。
 */
@Tag(name = "咨询会话")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/sessions")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final SessionDeletionService sessionDeletionService;
    private final RateLimitService rateLimitService;

    @OpLog(module = "咨询会话", action = "会话列表", recordParams = false)
    @Operation(summary = "会话列表")
    @GetMapping
    public Result<List<SessionResponse>> listSessions() {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(chatService.listSessions(user.getId()));
    }

    @OpLog(module = "咨询会话", action = "新建会话")
    @Operation(summary = "新建会话")
    @PostMapping
    public Result<SessionResponse> createSession(@Valid @RequestBody(required = false) SessionCreateRequest request) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        // 【学习】允许空 body 建会话；request 为 null 时补空对象，避免后面取字段 NPE
        SessionCreateRequest body = request == null ? new SessionCreateRequest() : request;
        return Result.ok(chatService.createSession(user.getId(), body));
    }

    @OpLog(module = "咨询会话", action = "删除会话")
    @Operation(summary = "删除会话")
    @DeleteMapping("/{id}")
    public Result<Void> deleteSession(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        // Iter-4：会话删后材料解绑，不级联删物理文件；与删会话同事务
        sessionDeletionService.deleteSession(user.getId(), id);
        return Result.ok();
    }

    @OpLog(module = "咨询会话", action = "消息历史", recordParams = false)
    @Operation(summary = "消息历史")
    @GetMapping("/{id}/messages")
    public Result<List<MessageResponse>> listMessages(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(chatService.listMessages(user.getId(), id));
    }

    @OpLog(module = "咨询会话", action = "发送消息")
    @Operation(summary = "发送消息（非流式）")
    @PostMapping("/{id}/messages")
    public Result<MessageResponse> sendMessage(
            @PathVariable("id") Long id,
            @Valid @RequestBody SendMessageRequest request) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        // 【学习·波次 C】发送也计入用户分钟配额，防刷
        rateLimitService.checkStreamAllowed(user.getId());
        MdcUtils.putSessionId(id);
        try {
            return Result.ok(chatService.sendMessage(user.getId(), id, request));
        } finally {
            MDC.remove(MdcKeys.SESSION_ID);
        }
    }

    @OpLog(module = "咨询会话", action = "流式发送消息")
    @Operation(summary = "发送消息（SSE 流式）")
    @PostMapping(value = "/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMessage(
            @PathVariable("id") Long id,
            @Valid @RequestBody SendMessageRequest request,
            HttpServletResponse response) {
        // 【学习】防代理缓冲头：让 delta 尽快到达浏览器，而不是攒一大包
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Connection", "keep-alive");
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        // 【学习·波次 C】用户级滑动窗口限流，超限 429
        rateLimitService.checkStreamAllowed(user.getId());
        MdcUtils.putSessionId(id);
        return chatService.streamMessage(user.getId(), id, request);
    }

    /**
     * 【学习】主动停止：与前端 AbortController 配合；真正停推送看 StreamGenerationGuard。
     */
    @OpLog(module = "咨询会话", action = "停止生成", recordParams = false)
    @Operation(summary = "停止当前会话的流式生成")
    @PostMapping("/{id}/messages/cancel")
    public Result<Void> cancelStream(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        MdcUtils.putSessionId(id);
        try {
            chatService.cancelStream(user.getId(), id);
            return Result.ok();
        } finally {
            MDC.remove(MdcKeys.SESSION_ID);
        }
    }
}
