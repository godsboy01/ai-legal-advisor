package com.winston.ailegaladvisor.modules.chat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.llm.LlmClient;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.llm.StreamCancelledException;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionCreateRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionResponse;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.chat.support.StreamGenerationGuard;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * 咨询会话业务。
 *
 * 【学习·一轮流式问答在这里编排】
 * 1. StreamGenerationGuard.tryBegin —— 同会话互斥
 * 2. 用户消息先落库（历史真相在 DB）
 * 3. buildPrompt 拉最近 SUCCESS 消息拼上下文
 * 4. chatStreamExecutor 异步跑 LLM，主线程立刻返回 SseEmitter
 * 5. 每段 token → emitter.send(event:delta)
 * 6. 结束 → 助手消息落库 SUCCESS/CANCELLED/FAILED → event:done
 */
@Slf4j
@Service
public class ChatService {

    private static final int HISTORY_LIMIT = 20;

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final LlmClient llmClient;
    private final StreamGenerationGuard streamGenerationGuard;
    private final Executor chatStreamExecutor;

    public ChatService(
            ChatSessionMapper chatSessionMapper,
            ChatMessageMapper chatMessageMapper,
            LlmClient llmClient,
            StreamGenerationGuard streamGenerationGuard,
            @Qualifier("chatStreamExecutor") Executor chatStreamExecutor) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
        this.llmClient = llmClient;
        this.streamGenerationGuard = streamGenerationGuard;
        this.chatStreamExecutor = chatStreamExecutor;
    }

    public List<SessionResponse> listSessions(Long userId) {
        return chatSessionMapper.selectList(new LambdaQueryWrapper<ChatSession>()
                        .eq(ChatSession::getUserId, userId)
                        .orderByDesc(ChatSession::getUpdatedAt))
                .stream()
                .map(this::toSessionResponse)
                .toList();
    }

    public SessionResponse createSession(Long userId, SessionCreateRequest request) {
        LocalDateTime now = LocalDateTime.now();
        ChatSession session = new ChatSession();
        session.setUserId(userId);
        session.setTitle(StringUtils.hasText(request.getTitle()) ? request.getTitle().trim() : "新会话");
        session.setCreatedAt(now);
        session.setUpdatedAt(now);
        chatSessionMapper.insert(session);
        return toSessionResponse(session);
    }

    /**
     * 硬删除会话及其全部消息。
     */
    public void deleteSession(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        streamGenerationGuard.requestCancel(sessionId);
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId));
        chatSessionMapper.deleteById(sessionId);
    }

    public List<MessageResponse> listMessages(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        return chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getSessionId, sessionId)
                        .orderByAsc(ChatMessage::getId))
                .stream()
                .map(this::toMessageResponse)
                .toList();
    }

    public MessageResponse sendMessage(Long userId, Long sessionId, SendMessageRequest request) {
        ChatSession session = requireOwnedSession(userId, sessionId);
        if (!streamGenerationGuard.tryBegin(sessionId)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前会话正在生成回复，请稍候");
        }
        try {
            saveUserMessage(session, request.getContent());
            List<LlmMessage> prompt = buildPrompt(sessionId);
            String answer = llmClient.chat(prompt);
            if (!StringUtils.hasText(answer)) {
                answer = "暂时没有生成有效回复，请稍后重试。";
            }
            return toMessageResponse(saveAssistantMessage(sessionId, answer, "SUCCESS"));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("同步调用 LLM 失败 sessionId={}", sessionId, ex);
            ChatMessage failed = saveAssistantMessage(sessionId, "生成失败：" + ex.getMessage(), "FAILED");
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), failed.getContent());
        } finally {
            streamGenerationGuard.end(sessionId);
        }
    }

    /**
     * 【学习】流式发送核心：主线程只做校验 + 落用户消息 + 提交异步任务，立刻返回 emitter。
     * 真正「边生成边推」在 runStreamTask。
     */
    public SseEmitter streamMessage(Long userId, Long sessionId, SendMessageRequest request) {
        requireOwnedSession(userId, sessionId);
        // 【学习】同会话互斥：第二个请求直接 409，避免两条流抢同一会话
        if (!streamGenerationGuard.tryBegin(sessionId)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前会话正在生成回复，请稍候");
        }

        ChatSession session = requireOwnedSession(userId, sessionId);
        saveUserMessage(session, request.getContent());
        List<LlmMessage> prompt = buildPrompt(sessionId);

        SseEmitter emitter = new SseEmitter(5 * 60_000L);
        // 连接结束/超时/错误时标记取消，让 LLM 回调尽快停发
        emitter.onCompletion(() -> streamGenerationGuard.requestCancel(sessionId));
        emitter.onTimeout(() -> {
            streamGenerationGuard.requestCancel(sessionId);
            emitter.complete();
        });
        emitter.onError(ex -> streamGenerationGuard.requestCancel(sessionId));

        try {
            // 【学习】业务线程池执行，不要占满 Tomcat 工作线程
            chatStreamExecutor.execute(() -> runStreamTask(sessionId, prompt, emitter));
        } catch (RejectedExecutionException ex) {
            streamGenerationGuard.end(sessionId);
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "系统繁忙，请稍后重试");
        }
        return emitter;
    }

    /**
     * 主动停止当前会话的流式生成。
     * 【学习】只置 cancel 标记；runStreamTask 下一轮 delta 时会读到并落 CANCELLED。
     */
    public void cancelStream(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        if (!streamGenerationGuard.isGenerating(sessionId)) {
            return;
        }
        streamGenerationGuard.requestCancel(sessionId);
        log.info("用户请求取消流式生成 sessionId={} userId={}", sessionId, userId);
    }

    /**
     * 【学习】异步任务：调 LLM → 每个 token 发 event:delta → 结束发 event:done 并落库。
     */
    private void runStreamTask(Long sessionId, List<LlmMessage> prompt, SseEmitter emitter) {
        StringBuilder full = new StringBuilder();
        try {
            llmClient.streamChat(prompt, delta -> {
                if (delta == null || delta.isEmpty()) {
                    return;
                }
                // 【学习】取消检查点：停止按钮 / 前端断线后不再往浏览器推字
                if (streamGenerationGuard.isCancelled(sessionId)) {
                    throw new StreamCancelledException();
                }
                full.append(delta);
                try {
                    emitter.send(SseEmitter.event()
                            .name("delta")
                            .data(delta, MediaType.TEXT_PLAIN));
                } catch (IOException e) {
                    streamGenerationGuard.requestCancel(sessionId);
                    throw new StreamCancelledException();
                }
            }, () -> streamGenerationGuard.isCancelled(sessionId));

            if (streamGenerationGuard.isCancelled(sessionId)) {
                finishCancelled(sessionId, emitter, full.toString());
                return;
            }
            ChatMessage assistant = saveAssistantMessage(sessionId, full.toString(), "SUCCESS");
            emitter.send(SseEmitter.event()
                    .name("done")
                    .data("{\"messageId\":" + assistant.getId() + ",\"status\":\"SUCCESS\"}",
                            MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (StreamCancelledException cancelled) {
            finishCancelled(sessionId, emitter, full.toString());
        } catch (Exception ex) {
            if (streamGenerationGuard.isCancelled(sessionId)) {
                finishCancelled(sessionId, emitter, full.toString());
                return;
            }
            log.error("流式调用 LLM 失败 sessionId={}", sessionId, ex);
            String content = full.isEmpty() ? ("生成失败：" + ex.getMessage()) : full.toString();
            ChatMessage failed = saveAssistantMessage(sessionId, content, "FAILED");
            try {
                emitter.send(SseEmitter.event()
                        .name("error")
                        .data("{\"messageId\":" + failed.getId() + ",\"message\":\""
                                + sanitizeJson(ex.getMessage()) + "\"}",
                                MediaType.APPLICATION_JSON));
            } catch (Exception ignored) {
                // ignore secondary send failure
            }
            emitter.completeWithError(ex);
        } finally {
            streamGenerationGuard.end(sessionId);
        }
    }

    private void finishCancelled(Long sessionId, SseEmitter emitter, String partial) {
        ChatMessage cancelled = saveAssistantMessage(
                sessionId,
                partial == null ? "" : partial,
                "CANCELLED");
        try {
            emitter.send(SseEmitter.event()
                    .name("done")
                    .data("{\"messageId\":" + cancelled.getId() + ",\"status\":\"CANCELLED\"}",
                            MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception ex) {
            log.debug("取消后 SSE 收尾失败 sessionId={}: {}", sessionId, ex.getMessage());
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // ignore
            }
        }
    }

    private void saveUserMessage(ChatSession session, String content) {
        LocalDateTime now = LocalDateTime.now();
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(session.getId());
        userMessage.setRole("user");
        userMessage.setContent(content.trim());
        userMessage.setStatus("SUCCESS");
        userMessage.setCreatedAt(now);
        chatMessageMapper.insert(userMessage);

        if ("新会话".equals(session.getTitle())) {
            String title = content.trim();
            if (title.length() > 30) {
                title = title.substring(0, 30) + "...";
            }
            session.setTitle(title);
        }
        session.setUpdatedAt(now);
        chatSessionMapper.updateById(session);
    }

    private ChatMessage saveAssistantMessage(Long sessionId, String content, String status) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(sessionId);
        message.setRole("assistant");
        message.setContent(content == null ? "" : content);
        message.setStatus(status);
        message.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(message);

        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session != null) {
            session.setUpdatedAt(LocalDateTime.now());
            chatSessionMapper.updateById(session);
        }
        return message;
    }

    private List<LlmMessage> buildPrompt(Long sessionId) {
        List<ChatMessage> history = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .eq(ChatMessage::getStatus, "SUCCESS")
                .orderByDesc(ChatMessage::getId)
                .last("LIMIT " + HISTORY_LIMIT));
        List<LlmMessage> prompt = new ArrayList<>();
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatMessage item = history.get(i);
            if ("user".equals(item.getRole()) || "assistant".equals(item.getRole())) {
                prompt.add(new LlmMessage(item.getRole(), item.getContent()));
            }
        }
        return prompt;
    }

    private ChatSession requireOwnedSession(Long userId, Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "会话不存在");
        }
        return session;
    }

    private SessionResponse toSessionResponse(ChatSession session) {
        SessionResponse response = new SessionResponse();
        response.setId(session.getId());
        response.setTitle(session.getTitle());
        response.setCreatedAt(session.getCreatedAt());
        response.setUpdatedAt(session.getUpdatedAt());
        return response;
    }

    private MessageResponse toMessageResponse(ChatMessage message) {
        MessageResponse response = new MessageResponse();
        response.setId(message.getId());
        response.setSessionId(message.getSessionId());
        response.setRole(message.getRole());
        response.setContent(message.getContent());
        response.setStatus(message.getStatus());
        response.setCreatedAt(message.getCreatedAt());
        return response;
    }

    private String sanitizeJson(String message) {
        if (message == null) {
            return "";
        }
        return message.replace("\"", "'").replace("\n", " ");
    }
}
