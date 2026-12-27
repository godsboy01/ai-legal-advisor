package com.winston.ailegaladvisor.modules.llmconfig.controller;

import com.winston.ailegaladvisor.modules.user.entity.User;
import com.winston.ailegaladvisor.security.CustomUserDetailsService;
import com.winston.ailegaladvisor.security.JwtService;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 本地 OpenAI 兼容端点：CUSTOM 允许空 Key / 自定义 Key；云厂商仍必须填 Key。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LlmProviderLocalOpenAiTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    void createCustomWithoutApiKeyReturns200() throws Exception {
        stubAdmin();
        mockMvc.perform(post("/api/v1/llm/providers")
                        .header("Authorization", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "local-openai-nokey",
                                  "name": "本地 OpenAI",
                                  "vendor": "CUSTOM",
                                  "baseUrl": "http://127.0.0.1:8000",
                                  "model": "local-model",
                                  "enabled": true
                                }
                                """)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.vendor").value("CUSTOM"))
                .andExpect(jsonPath("$.data.apiKeyMasked").value(""));
    }

    @Test
    void createCustomWithCustomApiKeyReturns200() throws Exception {
        stubAdmin();
        mockMvc.perform(post("/api/v1/llm/providers")
                        .header("Authorization", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "local-openai-custom-key",
                                  "name": "本地 OpenAI Key",
                                  "vendor": "CUSTOM",
                                  "baseUrl": "http://127.0.0.1:8000",
                                  "apiKey": "box-custom-key",
                                  "model": "local-model",
                                  "enabled": true
                                }
                                """)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.apiKeyMasked").value("box****-key"));
    }

    @Test
    void createDeepSeekWithoutApiKeyReturns400() throws Exception {
        stubAdmin();
        mockMvc.perform(post("/api/v1/llm/providers")
                        .header("Authorization", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "deepseek-missing-key",
                                  "name": "DeepSeek",
                                  "vendor": "DEEPSEEK",
                                  "baseUrl": "https://api.deepseek.com",
                                  "model": "deepseek-chat",
                                  "enabled": true
                                }
                                """)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请填写 API Key"));
    }

    @Test
    void testCustomWithoutApiKeyDoesNotRequireKey() throws Exception {
        stubAdmin();
        mockMvc.perform(post("/api/v1/llm/providers/test")
                        .header("Authorization", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "baseUrl": "http://127.0.0.1:1",
                                  "model": "local-model"
                                }
                                """)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", not(containsString("请填写 baseUrl / apiKey / model"))))
                .andExpect(jsonPath("$.message", containsString("连通性测试失败")));
    }

    private void stubAdmin() {
        when(userDetailsService.loadById(1L)).thenReturn(principal(1L, "admin", "ADMIN"));
    }

    private String adminToken() {
        return "Bearer " + jwtService.generateToken(1L, "admin", "ADMIN");
    }

    private static LoginUserDetails principal(Long id, String username, String role) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setPassword("n/a");
        user.setNickname(username);
        user.setStatus(1);
        user.setRole(role);
        return new LoginUserDetails(user);
    }
}
