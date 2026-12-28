package com.winston.ailegaladvisor.modules.llmconfig.controller;

import com.winston.ailegaladvisor.modules.llmconfig.entity.LlmProvider;
import com.winston.ailegaladvisor.modules.llmconfig.mapper.LlmProviderMapper;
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

import java.time.LocalDateTime;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LlmPreferenceTests {

    private static final long USER_ID = 21L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private LlmProviderMapper llmProviderMapper;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        when(userDetailsService.loadById(USER_ID)).thenReturn(principal());
    }

    @Test
    void preferenceWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/llm/preference").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void saveAndReadPreference() throws Exception {
        Long providerId = insertEnabledProvider("pref-box-" + System.nanoTime());

        mockMvc.perform(put("/api/v1/llm/preference")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerId\":" + providerId + "}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.providerId").value(providerId.intValue()));

        mockMvc.perform(get("/api/v1/llm/preference")
                        .header("Authorization", bearer())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.providerId").value(providerId.intValue()));
    }

    @Test
    void saveUnknownProviderReturns400() throws Exception {
        mockMvc.perform(put("/api/v1/llm/preference")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerId\":999999}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private Long insertEnabledProvider(String code) {
        LlmProvider row = new LlmProvider();
        row.setCode(code);
        row.setName("偏好测试模型");
        row.setVendor("CUSTOM");
        row.setBaseUrl("http://127.0.0.1:17135");
        row.setApiKeyEnc("local");
        row.setModel("local-model");
        row.setEnabled(true);
        row.setIsDefault(false);
        row.setSortOrder(9);
        row.setCreatedAt(LocalDateTime.now());
        row.setUpdatedAt(LocalDateTime.now());
        llmProviderMapper.insert(row);
        return row.getId();
    }

    private String bearer() {
        return "Bearer " + jwtService.generateToken(USER_ID, "pref-user", "USER");
    }

    private static LoginUserDetails principal() {
        User user = new User();
        user.setId(USER_ID);
        user.setUsername("pref-user");
        user.setPassword("n/a");
        user.setNickname("pref-user");
        user.setStatus(1);
        user.setRole("USER");
        return new LoginUserDetails(user);
    }
}
