package com.winston.ailegaladvisor.modules.chat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.llm.LlmClient;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionCreateRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionResponse;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 咨询会话业务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int HISTORY_LIMIT = 20;

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final LlmClient llmClient;
    private final ExecutorService streamExecutor = Executors.newCachedThreadPool();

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
        saveUserMessage(session, request.getContent());

        List<LlmMessage> prompt = buildPrompt(sessionId);
        String answer;
        try {
            answer = llmClient.chat(prompt);
            if (!StringUtils.hasText(answer)) {
                answer = "暂时没有生成有效回复，请稍后重试。";
            }
            return toMessageResponse(saveAssistantMessage(sessionId, answer, "SUCCESS"));
        } catch (Exception ex) {
            log.error("同步调用 LLM 失败 sessionId={}", sessionId, ex);
            ChatMessage failed = saveAssistantMessage(sessionId, "生成失败：" + ex.getMessage(), "FAILED");
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), failed.getContent());
        }
    }

    public SseEmitter streamMessage(Long userId, Long sessionId, SendMessageRequest request) {
        ChatSession session = requireOwnedSession(userId, sessionId);
        saveUserMessage(session, request.getContent());
        List<LlmMessage> prompt = buildPrompt(sessionId);

        SseEmitter emitter = new SseEmitter(5 * 60_000L);
        streamExecutor.execute(() -> {
            StringBuilder full = new StringBuilder();
            try {
                llmClient.streamChat(prompt, delta -> {
                    if (delta == null || delta.isEmpty()) {
                        return;
                    }
                    full.append(delta);
                    try {
                        // 纯文本增量，避免 JSON 序列化带来的额外引号/延迟
                        emitter.send(SseEmitter.event()
                                .name("delta")
                                .data(delta, MediaType.TEXT_PLAIN));
                    } catch (IOException e) {
                        throw new IllegalStateException("SSE 推送失败", e);
                    }
                });
                ChatMessage assistant = saveAssistantMessage(sessionId, full.toString(), "SUCCESS");
                emitter.send(SseEmitter.event()
                        .name("done")
                        .data("{\"messageId\":" + assistant.getId() + ",\"status\":\"SUCCESS\"}",
                                MediaType.APPLICATION_JSON));
                emitter.complete();
            } catch (Exception ex) {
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
            }
        });
        return emitter;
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
