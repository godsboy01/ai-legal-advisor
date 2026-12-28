package com.winston.ailegaladvisor.modules.chat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.mdc.MdcUtils;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.llm.LlmGateway;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import com.winston.ailegaladvisor.integration.llm.StreamCancelledException;
import com.winston.ailegaladvisor.integration.rag.LawCitation;
import com.winston.ailegaladvisor.integration.rag.RagFacade;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionCreateRequest;
import com.winston.ailegaladvisor.modules.chat.dto.SessionResponse;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.chat.support.ChatCitationCodec;
import com.winston.ailegaladvisor.modules.chat.support.ChatRagRouter;
import com.winston.ailegaladvisor.modules.chat.support.SessionPromptAssembler;
import com.winston.ailegaladvisor.modules.chat.support.StreamGenerationGuard;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * 咨询会话业务。
 *
 * 【学习·一轮流式问答在这里编排】
 * 1. StreamGenerationGuard.tryBegin —— 同会话互斥
 * 2. 校验用户输入长度（maxUserChars）→ 用户消息先落库
 * 3. ChatRagRouter 判断是否检索 → 需要时 RagFacade 检索 → SessionPromptAssembler 拼上下文
 * 4. chatStreamExecutor 异步跑 LLM，主线程立刻返回 SseEmitter
 * 5. 每段 token event:delta → 回答完成后 event:citations（如有）→ event:done
 */
@Slf4j
@Service
public class ChatService {

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final LlmGateway llmGateway;
    private final LlmProperties llmProperties;
    private final StreamGenerationGuard streamGenerationGuard;
    private final SessionPromptAssembler sessionPromptAssembler;
    private final ChatRagRouter chatRagRouter;
    private final RagFacade ragFacade;
    private final ChatPersistenceService chatPersistenceService;
    private final Executor chatStreamExecutor;

    public ChatService(
            ChatSessionMapper chatSessionMapper,
            ChatMessageMapper chatMessageMapper,
            LlmGateway llmGateway,
            LlmProperties llmProperties,
            StreamGenerationGuard streamGenerationGuard,
            SessionPromptAssembler sessionPromptAssembler,
            ChatRagRouter chatRagRouter,
            RagFacade ragFacade,
            ChatPersistenceService chatPersistenceService,
            @Qualifier("chatStreamExecutor") Executor chatStreamExecutor) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
        this.llmGateway = llmGateway;
        this.llmProperties = llmProperties;
        this.streamGenerationGuard = streamGenerationGuard;
        this.sessionPromptAssembler = sessionPromptAssembler;
        this.chatRagRouter = chatRagRouter;
        this.ragFacade = ragFacade;
        this.chatPersistenceService = chatPersistenceService;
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
     * 硬删除会话及其全部消息；材料仅解绑 session，不级联删文件。
     * 两表删除同事务，避免只删掉一半。
     */
    @Transactional
    public void deleteSession(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        streamGenerationGuard.requestCancel(sessionId);
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId));
        chatSessionMapper.deleteById(sessionId);
    }

    /**
     * 历史引用以落库当时的 citations_json 为准。
     * 改版前或当时未检索的消息保持空引用，打开会话时不重新检索补齐。
     */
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
        MdcUtils.putSessionId(sessionId);
        ChatSession session = requireOwnedSession(userId, sessionId);
        String content = requireValidUserContent(request.getContent());
        if (!streamGenerationGuard.tryBegin(sessionId)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前会话正在生成回复，请稍候");
        }
        try {
            chatPersistenceService.saveUserMessage(session, content);
            List<LawCitation> citations = retrieveIfNeeded(sessionId, content, request.getProviderId());
            List<LlmMessage> prompt = sessionPromptAssembler.assemble(sessionId, citations);
            log.debug("同步调用 LLM sessionId={} promptMessages={} citations={}",
                    sessionId, prompt.size(), citations.size());
            String answer = llmGateway.chat(request.getProviderId(), prompt);
            if (!StringUtils.hasText(answer)) {
                answer = "暂时没有生成有效回复，请稍后重试。";
            }
            return toMessageResponse(chatPersistenceService.saveAssistantMessage(
                    sessionId, answer, "SUCCESS", citations));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("同步调用 LLM 失败 sessionId={}", sessionId, ex);
            ChatMessage failed = chatPersistenceService.saveAssistantMessage(
                    sessionId, "生成失败：" + ex.getMessage(), "FAILED");
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), failed.getContent());
        } finally {
            streamGenerationGuard.end(sessionId);
        }
    }

    /**
     * 【学习】流式发送核心：主线程只做校验 + 落用户消息 + 提交异步任务，立刻返回 emitter。
     * 真正「检索 + 边生成边推」在 runStreamTask。
     */
    public SseEmitter streamMessage(Long userId, Long sessionId, SendMessageRequest request) {
        MdcUtils.putSessionId(sessionId);
        requireOwnedSession(userId, sessionId);
        String content = requireValidUserContent(request.getContent());
        // 【学习】同会话互斥：第二个请求直接 409，避免两条流抢同一会话
        if (!streamGenerationGuard.tryBegin(sessionId)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前会话正在生成回复，请稍候");
        }

        SseEmitter emitter;
        // 【学习】tryBegin 之后、异步任务接手之前，任何失败都必须释放生成权，否则会话永久 409。
        // 事务 A 必须在 execute 之前返回（返回即提交），异步线程的 SessionPromptAssembler 才能读到本轮用户消息。
        try {
            ChatSession session = requireOwnedSession(userId, sessionId);
            chatPersistenceService.saveUserMessage(session, content);

            emitter = new SseEmitter(5 * 60_000L);
            // 连接结束/超时/错误时标记取消，让 LLM 回调尽快停发
            emitter.onCompletion(() -> streamGenerationGuard.requestCancel(sessionId));
            emitter.onTimeout(() -> {
                streamGenerationGuard.requestCancel(sessionId);
                emitter.complete();
            });
            emitter.onError(ex -> streamGenerationGuard.requestCancel(sessionId));

            // 【学习·波次 C】异步线程拷贝 MDC，日志仍带 traceId/userId/sessionId
            chatStreamExecutor.execute(MdcUtils.wrap(() ->
                    runStreamTask(sessionId, content, request.getProviderId(), emitter)));
        } catch (RejectedExecutionException ex) {
            streamGenerationGuard.end(sessionId);
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "系统繁忙，请稍后重试");
        } catch (RuntimeException ex) {
            // 只覆盖「任务提交成功之前」的失败；提交成功后由 runStreamTask 的 finally 负责 end，
            // 外层不能再 end 一次（会误删下一轮生成的标记）。
            streamGenerationGuard.end(sessionId);
            throw ex;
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
     * 【学习】异步任务：按需 RAG 检索 → LLM delta → 回答完成后 citations → done。
     */
    private void runStreamTask(Long sessionId, String userQuery, Long providerId, SseEmitter emitter) {
        StringBuilder full = new StringBuilder();
        List<LawCitation> citations = List.of();
        try {
            citations = retrieveIfNeeded(sessionId, userQuery, providerId);
            List<LlmMessage> prompt = sessionPromptAssembler.assemble(sessionId, citations);
            log.debug("流式调用 LLM sessionId={} providerId={} promptMessages={} citations={} mode={}",
                    sessionId, providerId, prompt.size(), citations.size(), ragFacade.mode());

            List<LawCitation> finalCitations = citations;
            llmGateway.streamChat(providerId, prompt, delta -> {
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
                finishCancelled(sessionId, emitter, full.toString(), citations);
                return;
            }
            ChatMessage assistant = chatPersistenceService.saveAssistantMessage(
                    sessionId, full.toString(), "SUCCESS", finalCitations);
            if (!finalCitations.isEmpty()) {
                emitter.send(SseEmitter.event()
                        .name("citations")
                        .data(ChatCitationCodec.toSseJson(finalCitations), MediaType.APPLICATION_JSON));
            }
            emitter.send(SseEmitter.event()
                    .name("done")
                    .data("{\"messageId\":" + assistant.getId()
                            + ",\"status\":\"SUCCESS\""
                            + ",\"citations\":" + ChatCitationCodec.toSseJson(finalCitations) + "}",
                            MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (StreamCancelledException cancelled) {
            finishCancelled(sessionId, emitter, full.toString(), citations);
        } catch (Exception ex) {
            if (streamGenerationGuard.isCancelled(sessionId)) {
                finishCancelled(sessionId, emitter, full.toString(), citations);
                return;
            }
            log.error("流式调用 LLM 失败 sessionId={}", sessionId, ex);
            String content = full.isEmpty() ? ("生成失败：" + ex.getMessage()) : full.toString();
            ChatMessage failed = chatPersistenceService.saveAssistantMessage(
                    sessionId, content, "FAILED", citations);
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

    private List<LawCitation> retrieveIfNeeded(Long sessionId, String userQuery, Long providerId) {
        long routeStarted = System.nanoTime();
        ChatRagRouter.RagDecision decision = chatRagRouter.decide(sessionId, userQuery, providerId);
        long routeMs = (System.nanoTime() - routeStarted) / 1_000_000L;
        if (!decision.needRag()) {
            log.info("RAG两段式 sessionId={} needRag=false routeMs={} retrieveMs=0 citations=0",
                    sessionId, routeMs);
            return List.of();
        }
        long retrieveStarted = System.nanoTime();
        List<LawCitation> citations = ragFacade.retrieve(decision.query());
        long retrieveMs = (System.nanoTime() - retrieveStarted) / 1_000_000L;
        log.info("RAG两段式 sessionId={} needRag=true routeMs={} retrieveMs={} citations={}",
                sessionId, routeMs, retrieveMs, citations.size());
        return citations;
    }

    private void finishCancelled(Long sessionId, SseEmitter emitter, String partial,
                                 List<LawCitation> citations) {
        ChatMessage cancelled = chatPersistenceService.saveAssistantMessage(
                sessionId,
                partial == null ? "" : partial,
                "CANCELLED",
                citations);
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

    /**
     * 【学习·波次 B】单条用户输入硬上限，避免一次塞爆上下文 / 费用。
     */
    private String requireValidUserContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "消息内容不能为空");
        }
        String trimmed = content.trim();
        int max = Math.max(1, llmProperties.getMaxUserChars());
        if (trimmed.length() > max) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "消息过长，最多 " + max + " 个字符");
        }
        return trimmed;
    }

    private ChatSession requireOwnedSession(Long userId, Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "会话不存在");
        }
        return session;
    }

    /**
     * 供材料等模块校验会话归属。
     */
    public void assertOwnedSession(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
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
        response.setCitations(ChatCitationCodec.fromJson(message.getCitationsJson()));
        return response;
    }

    private String sanitizeJson(String message) {
        if (message == null) {
            return "";
        }
        return message.replace("\"", "'").replace("\n", " ");
    }
}
