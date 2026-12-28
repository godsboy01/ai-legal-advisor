package com.winston.ailegaladvisor.modules.chat.support;

import com.winston.ailegaladvisor.eval.EvalJsonl;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.integration.storage.StoredObject;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class SessionMaterialPromptTests {

    @Autowired
    private SessionPromptAssembler assembler;
    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private UserFileMapper userFileMapper;
    @Autowired
    private FileStorage fileStorage;

    @Test
    void assembleInjectsUploadedTxtMaterial() {
        ChatSession session = new ChatSession();
        session.setUserId(21L);
        session.setTitle("material");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);

        ChatMessage user = new ChatMessage();
        user.setSessionId(session.getId());
        user.setRole("user");
        user.setContent("根据我上传的合同，押金约定是多少？");
        user.setStatus("SUCCESS");
        user.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(user);

        byte[] bytes = "房屋租赁合同：押金为人民币叁仟元整，到期无违约应予退还。".getBytes(StandardCharsets.UTF_8);
        StoredObject stored = fileStorage.store(new ByteArrayInputStream(bytes), "txt", "text/plain");

        UserFile file = new UserFile();
        file.setUserId(21L);
        file.setSessionId(session.getId());
        file.setOriginalName("lease-contract.txt");
        file.setContentType("text/plain");
        file.setSizeBytes((long) bytes.length);
        file.setStorageKey(stored.storageKey());
        file.setStatus("ACTIVE");
        file.setCreatedAt(LocalDateTime.now());
        userFileMapper.insert(file);

        List<LlmMessage> prompt = assembler.assemble(session.getId(), List.of());
        String joined = prompt.stream().map(LlmMessage::getContent).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(joined.contains("叁仟元"), joined);
        assertTrue(joined.contains("lease-contract.txt"), joined);
        assertTrue(prompt.stream().anyMatch(item -> "system".equals(item.getRole())));
    }

    @Test
    void assembleInjectsEvalLeaseDepositMaterial() {
        ChatSession session = new ChatSession();
        session.setUserId(21L);
        session.setTitle("eval-material");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);

        ChatMessage user = new ChatMessage();
        user.setSessionId(session.getId());
        user.setRole("user");
        user.setContent("根据我上传的材料，押金约定是多少？");
        user.setStatus("SUCCESS");
        user.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(user);

        String text = EvalJsonl.readUtf8("eval/materials/lease-deposit-8600.txt");
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        StoredObject stored = fileStorage.store(new ByteArrayInputStream(bytes), "txt", "text/plain");

        UserFile file = new UserFile();
        file.setUserId(21L);
        file.setSessionId(session.getId());
        file.setOriginalName("lease-deposit-8600.txt");
        file.setContentType("text/plain");
        file.setSizeBytes((long) bytes.length);
        file.setStorageKey(stored.storageKey());
        file.setStatus("ACTIVE");
        file.setCreatedAt(LocalDateTime.now());
        userFileMapper.insert(file);

        List<LlmMessage> prompt = assembler.assemble(session.getId(), List.of());
        String joined = prompt.stream().map(LlmMessage::getContent).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(joined.contains("8600"), joined);
        assertTrue(joined.contains("HT-2026-8600"), joined);
        assertTrue(joined.contains("lease-deposit-8600.txt"), joined);
    }
}
