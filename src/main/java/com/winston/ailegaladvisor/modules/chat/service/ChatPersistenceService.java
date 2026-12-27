package com.winston.ailegaladvisor.modules.chat.service;

import com.winston.ailegaladvisor.integration.rag.LawCitation;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.chat.support.ChatCitationCodec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话消息持久化：一段问答拆成两段短事务。
 * <p>
 * 事务 A：用户消息 insert + 会话标题 / updated_at update（{@link #saveUserMessage}）。
 * 事务 B：助手消息 insert + 会话 updated_at update（{@link #saveAssistantMessage}）。
 * LLM / RAG 调用留在事务外，由调用方编排：同步路径在 A、B 之间，流式路径在 A 提交之后。
 * <p>
 * 【学习】为什么必须是单独一个 bean，而不是继续留在 {@link ChatService} 里：
 * Spring 的 {@link Transactional} 靠 AOP 代理生效。同类方法内部自调用（{@code this.saveUserMessage(...)}）
 * 不经过代理，写在私有方法上的事务注解会**静默失效**——编译、启动、verify.sh 全都不报错，但事务根本不存在。
 * 把事务方法放到被注入的 bean 的 public 方法上，调用方拿到的是代理对象，事务边界才真实成立。
 * 以后若要合并这两个方法，先想清楚这一点，别把事务注解搬回同类私有方法。
 * <p>
 * 注意：本 bean 只做落库，禁止在此调用 LLM / RAG 门面接口（LlmGateway / RagFacade），否则网络调用会被圈进事务
 * （长时间占用连接、锁 chat_session 行，且失败时把用户消息一起回滚）。
 */
@Service
@RequiredArgsConstructor
public class ChatPersistenceService {

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;

    /**
     * 事务 A：落用户消息；首条消息顺带把会话标题从「新会话」派生为输入摘要，并刷新 updated_at。
     */
    @Transactional
    public void saveUserMessage(ChatSession session, String content) {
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

    /**
     * 事务 B：落助手消息（SUCCESS / FAILED / CANCELLED 共用），刷新会话 updated_at。
     */
    @Transactional
    public ChatMessage saveAssistantMessage(Long sessionId, String content, String status) {
        return saveAssistantMessage(sessionId, content, status, List.of());
    }

    @Transactional
    public ChatMessage saveAssistantMessage(Long sessionId, String content, String status,
                                            List<LawCitation> citations) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(sessionId);
        message.setRole("assistant");
        message.setContent(content == null ? "" : content);
        message.setCitationsJson(ChatCitationCodec.toJson(citations));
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
}
