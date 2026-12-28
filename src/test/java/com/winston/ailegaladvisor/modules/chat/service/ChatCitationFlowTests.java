package com.winston.ailegaladvisor.modules.chat.service;

import com.winston.ailegaladvisor.integration.rag.KnowledgeRagStore;
import com.winston.ailegaladvisor.modules.chat.dto.MessageResponse;
import com.winston.ailegaladvisor.modules.chat.dto.SendMessageRequest;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.entity.ChatSession;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatSessionMapper;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawDocument;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawChunkMapper;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawDocumentMapper;
import com.winston.ailegaladvisor.modules.user.entity.User;
import com.winston.ailegaladvisor.security.CustomUserDetailsService;
import com.winston.ailegaladvisor.security.JwtService;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatCitationFlowTests {

    private static final long USER_ID = 11L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private LawDocumentMapper lawDocumentMapper;
    @Autowired
    private LawChunkMapper lawChunkMapper;
    @Autowired
    private KnowledgeRagStore knowledgeRagStore;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        when(userDetailsService.loadById(USER_ID)).thenReturn(principal());
    }

    @Test
    void greetingSyncHasNoCitations() {
        Long sessionId = createSession();
        SendMessageRequest request = new SendMessageRequest();
        request.setContent("你好");

        MessageResponse response = chatService.sendMessage(USER_ID, sessionId, request);

        assertTrue(response.getCitations() == null || response.getCitations().isEmpty());
    }

    @Test
    void thanksSyncHasNoCitations() {
        Long sessionId = createSession();
        SendMessageRequest request = new SendMessageRequest();
        request.setContent("谢谢");

        MessageResponse response = chatService.sendMessage(USER_ID, sessionId, request);

        assertTrue(response.getCitations() == null || response.getCitations().isEmpty());
    }

    @Test
    void greetingPrefixedLegalQuestionStillRetrieves() {
        seedKnowledge();
        Long sessionId = createSession();
        SendMessageRequest request = new SendMessageRequest();
        request.setContent("你好，房东到期不退押金怎么办");

        MessageResponse response = chatService.sendMessage(USER_ID, sessionId, request);

        assertNotNull(response.getCitations());
        assertFalse(response.getCitations().isEmpty());
    }

    @Test
    void legalSyncPersistsCitationsForHistory() {
        seedKnowledge();
        Long sessionId = createSession();
        SendMessageRequest request = new SendMessageRequest();
        request.setContent("房东到期不退押金怎么办");

        MessageResponse response = chatService.sendMessage(USER_ID, sessionId, request);
        assertNotNull(response.getCitations());
        assertFalse(response.getCitations().isEmpty());

        List<MessageResponse> history = chatService.listMessages(USER_ID, sessionId);
        MessageResponse assistant = history.stream()
                .filter(item -> "assistant".equals(item.getRole()))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertNotNull(assistant.getCitations());
        assertFalse(assistant.getCitations().isEmpty());
        assertTrue(assistant.getCitations().get(0).getContent().contains("押金"));
    }

    @Test
    void historyApiReturnsPersistedCitations() throws Exception {
        Long sessionId = createSession();
        ChatMessage assistant = new ChatMessage();
        assistant.setSessionId(sessionId);
        assistant.setRole("assistant");
        assistant.setContent("可以要求返还押金。");
        assistant.setCitationsJson("[{\"id\":\"doc-1#0\",\"title\":\"民法典押金\",\"source\":\"租赁\",\"content\":\"押金应当返还\"}]");
        assistant.setStatus("SUCCESS");
        assistant.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(assistant);

        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/messages")
                        .header("Authorization", bearer())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].citations[0].title").value("民法典押金"))
                .andExpect(jsonPath("$.data[0].citations[0].content").value("押金应当返还"));
    }

    @Test
    void historyApiKeepsLegacyMessagesWithoutCitations() throws Exception {
        Long sessionId = createSession();
        ChatMessage assistant = new ChatMessage();
        assistant.setSessionId(sessionId);
        assistant.setRole("assistant");
        assistant.setContent("这是改版前的历史回答。");
        assistant.setCitationsJson(null);
        assistant.setStatus("SUCCESS");
        assistant.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(assistant);

        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/messages")
                        .header("Authorization", bearer())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].content").value("这是改版前的历史回答。"))
                .andExpect(jsonPath("$.data[0].citations").isEmpty());
    }

    @Test
    void streamSendsCitationsAfterDeltas() throws Exception {
        seedKnowledge();
        Long sessionId = createSession();

        MvcResult started = mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/messages/stream")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{\"content\":\"房东到期不退押金怎么办\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult finished = mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn();
        String body = finished.getResponse().getContentAsString();
        int firstDelta = indexOfEvent(body, "delta");
        int citations = indexOfEvent(body, "citations");
        int done = indexOfEvent(body, "done");
        assertTrue(firstDelta >= 0, "应有 delta: " + body);
        assertTrue(citations > firstDelta, "citations 应出现在 delta 之后: " + body);
        assertTrue(done > citations, "done 应出现在 citations 之后: " + body);
    }

    @Test
    void greetingStreamHasNoCitationsEvent() throws Exception {
        Long sessionId = createSession();

        MvcResult started = mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/messages/stream")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{\"content\":\"你好\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult finished = mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn();
        String body = finished.getResponse().getContentAsString();
        assertTrue(indexOfEvent(body, "delta") >= 0, body);
        assertTrue(indexOfEvent(body, "citations") < 0, "闲聊不应推 citations: " + body);
        assertTrue(indexOfEvent(body, "done") >= 0, body);
    }

    private void seedKnowledge() {
        if (lawChunkMapper.selectCount(null) > 0) {
            knowledgeRagStore.reloadFromDatabase();
            return;
        }
        LawDocument document = new LawDocument();
        document.setUserId(USER_ID);
        document.setTitle("房屋租赁规定");
        document.setCategory("CIVIL");
        document.setOriginalName("lease.txt");
        document.setContentType("text/plain");
        document.setSizeBytes(32L);
        document.setStorageKey("test-lease-" + System.nanoTime());
        document.setChunkCount(1);
        document.setStatus("ACTIVE");
        document.setCreatedAt(LocalDateTime.now());
        lawDocumentMapper.insert(document);

        LawChunkRecord chunk = new LawChunkRecord();
        chunk.setDocumentId(document.getId());
        chunk.setChunkIndex(0);
        chunk.setTitle("押金返还");
        chunk.setSource("房屋租赁规定");
        chunk.setContent("租赁期限届满，出租人应当返还押金。承租人请求返还押金的，人民法院应予支持。");
        chunk.setChunkKind("WINDOW");
        chunk.setStatus("ACTIVE");
        chunk.setCreatedAt(LocalDateTime.now());
        lawChunkMapper.insert(chunk);
        knowledgeRagStore.reloadFromDatabase();
    }

    private Long createSession() {
        ChatSession session = new ChatSession();
        session.setUserId(USER_ID);
        session.setTitle("citation-flow");
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);
        return session.getId();
    }

    private String bearer() {
        return "Bearer " + jwtService.generateToken(USER_ID, "cite-user", "USER");
    }

    private static int indexOfEvent(String body, String event) {
        String token = "event:" + event;
        int idx = body.indexOf(token);
        if (idx >= 0) {
            return idx;
        }
        return body.indexOf("event: " + event);
    }

    private static LoginUserDetails principal() {
        User user = new User();
        user.setId(USER_ID);
        user.setUsername("cite-user");
        user.setPassword("n/a");
        user.setNickname("cite-user");
        user.setStatus(1);
        user.setRole("USER");
        return new LoginUserDetails(user);
    }
}
