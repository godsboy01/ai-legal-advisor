package com.winston.ailegaladvisor.modules.chat.service;

import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import com.winston.ailegaladvisor.modules.file.mapper.UserFileMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest
@ActiveProfiles("test")
class SessionDeletionTests {

    @Autowired
    private SessionDeletionService sessionDeletionService;
    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private UserFileMapper userFileMapper;

    @Test
    void deleteSessionUnbindsFiles() {
        ChatSession session = new ChatSession();
        session.setUserId(7L);
        session.setTitle("to-delete");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);

        ChatMessage message = new ChatMessage();
        message.setSessionId(session.getId());
        message.setRole("user");
        message.setContent("hi");
        message.setStatus("SUCCESS");
        message.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(message);

        UserFile file = new UserFile();
        file.setUserId(7L);
        file.setSessionId(session.getId());
        file.setOriginalName("a.txt");
        file.setContentType("text/plain");
        file.setSizeBytes(1L);
        file.setStorageKey("test/" + session.getId() + ".txt");
        file.setStatus("ACTIVE");
        file.setCreatedAt(LocalDateTime.now());
        userFileMapper.insert(file);

        sessionDeletionService.deleteSession(7L, session.getId());

        assertNull(chatSessionMapper.selectById(session.getId()));
        UserFile rebound = userFileMapper.selectById(file.getId());
        assertNull(rebound.getSessionId());
        userFileMapper.deleteById(file.getId());
    }
}
