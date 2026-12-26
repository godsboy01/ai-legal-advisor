package com.winston.ailegaladvisor.modules.chat.service;

import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class ChatPersistenceRollbackTests {

    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void rollbackRemovesUncommittedMessage() {
        ChatSession session = new ChatSession();
        session.setUserId(1L);
        session.setTitle("rollback");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            ChatMessage message = new ChatMessage();
            message.setSessionId(session.getId());
            message.setRole("user");
            message.setContent("should rollback");
            message.setStatus("SUCCESS");
            message.setCreatedAt(LocalDateTime.now());
            chatMessageMapper.insert(message);
            throw new IllegalStateException("force rollback");
        }));

        Long remaining = chatMessageMapper.selectCount(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, session.getId()));
        assertEquals(0L, remaining);
        chatSessionMapper.deleteById(session.getId());
    }
}
