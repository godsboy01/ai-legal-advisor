package com.winston.ailegaladvisor.modules.chat.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.winston.ailegaladvisor.eval.EvalJsonl;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.rag.KnowledgeRagStore;
import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.integration.storage.StoredObject;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.chat.support.SessionPromptAssembler;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import com.winston.ailegaladvisor.modules.file.mapper.UserFileMapper;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawDocument;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawChunkMapper;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawDocumentMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class ChatFlowRegressionTests {

    private static final long USER_ID = 31L;

    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private UserFileMapper userFileMapper;
    @Autowired
    private FileStorage fileStorage;
    @Autowired
    private SessionPromptAssembler assembler;
    @Autowired
    private LawDocumentMapper lawDocumentMapper;
    @Autowired
    private LawChunkMapper lawChunkMapper;
    @Autowired
    private KnowledgeRagStore knowledgeRagStore;

    static Stream<JSONObject> flowSet() {
        return EvalJsonl.load("eval/regression-flow.jsonl").stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("flowSet")
    void flowRegressionSet(JSONObject row) {
        JSONObject expect = row.getJSONObject("expect");
        if (row.getBool("seedKnowledge", false)) {
            seedDepositKnowledge();
        }
        Long sessionId = createSession();
        String material = row.getStr("material");
        if (material != null && !material.isBlank()) {
            attachMaterial(sessionId, material);
        }

        if (expect.containsKey("promptMustInclude")) {
            ChatMessage user = new ChatMessage();
            user.setSessionId(sessionId);
            user.setRole("user");
            user.setContent(row.getStr("query"));
            user.setStatus("SUCCESS");
            user.setCreatedAt(LocalDateTime.now());
            chatMessageMapper.insert(user);
            List<LlmMessage> prompt = assembler.assemble(sessionId, List.of());
            String joined = prompt.stream().map(LlmMessage::getContent).reduce("", (a, b) -> a + "\n" + b);
            JSONArray needles = expect.getJSONArray("promptMustInclude");
            for (int i = 0; i < needles.size(); i++) {
                String needle = needles.getStr(i);
                assertTrue(joined.contains(needle), row.getStr("id") + " Prompt 应含 " + needle + " 实际=" + joined);
            }
            return;
        }

        SendMessageRequest request = new SendMessageRequest();
        request.setContent(row.getStr("query"));
        MessageResponse response = chatService.sendMessage(USER_ID, sessionId, request);
        String citationMode = expect.getStr("citations");
        if ("empty".equals(citationMode)) {
            assertTrue(response.getCitations() == null || response.getCitations().isEmpty(),
                    row.getStr("id") + " 闲聊不应有引用");
        }
        if ("required".equals(citationMode)) {
            assertNotNull(response.getCitations(), row.getStr("id"));
            assertFalse(response.getCitations().isEmpty(), row.getStr("id") + " 法律问句应有引用");
            if (expect.containsKey("citationMustContain")) {
                String needle = expect.getStr("citationMustContain");
                boolean hit = response.getCitations().stream()
                        .anyMatch(item -> contains(item.getTitle(), needle) || contains(item.getContent(), needle));
                assertTrue(hit, row.getStr("id") + " 引用应含 " + needle);
            }
        }
    }

    private void seedDepositKnowledge() {
        boolean already = lawChunkMapper.selectList(null).stream()
                .anyMatch(chunk -> chunk.getContent() != null && chunk.getContent().contains("押金"));
        if (already) {
            knowledgeRagStore.reloadFromDatabase();
            return;
        }
        String content = EvalJsonl.readUtf8("eval/knowledge/lease-deposit-sample.txt");
        LawDocument document = new LawDocument();
        document.setUserId(USER_ID);
        document.setTitle("房屋租赁押金规定");
        document.setCategory("CIVIL");
        document.setOriginalName("lease-deposit-sample.txt");
        document.setContentType("text/plain");
        document.setSizeBytes((long) content.getBytes(StandardCharsets.UTF_8).length);
        document.setStorageKey("eval-deposit-" + System.nanoTime());
        document.setChunkCount(1);
        document.setStatus("ACTIVE");
        document.setCreatedAt(LocalDateTime.now());
        lawDocumentMapper.insert(document);

        LawChunkRecord chunk = new LawChunkRecord();
        chunk.setDocumentId(document.getId());
        chunk.setChunkIndex(0);
        chunk.setTitle("押金返还");
        chunk.setSource("房屋租赁押金规定");
        chunk.setContent(content);
        chunk.setChunkKind("WINDOW");
        chunk.setStatus("ACTIVE");
        chunk.setCreatedAt(LocalDateTime.now());
        lawChunkMapper.insert(chunk);
        knowledgeRagStore.reloadFromDatabase();
    }

    private void attachMaterial(Long sessionId, String filename) {
        String text = EvalJsonl.readUtf8("eval/materials/" + filename);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        StoredObject stored = fileStorage.store(new ByteArrayInputStream(bytes), "txt", "text/plain");
        UserFile file = new UserFile();
        file.setUserId(USER_ID);
        file.setSessionId(sessionId);
        file.setOriginalName(filename);
        file.setContentType("text/plain");
        file.setSizeBytes((long) bytes.length);
        file.setStorageKey(stored.storageKey());
        file.setStatus("ACTIVE");
        file.setCreatedAt(LocalDateTime.now());
        userFileMapper.insert(file);
    }

    private Long createSession() {
        ChatSession session = new ChatSession();
        session.setUserId(USER_ID);
        session.setTitle("eval-flow");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);
        return session.getId();
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.contains(needle);
    }
}
