package com.winston.ailegaladvisor.modules.knowledge.controller;

import com.winston.ailegaladvisor.modules.knowledge.service.LawKnowledgeService;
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

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 知识库写操作鉴权：未登录 401，USER 403，ADMIN 放行。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LawKnowledgeAuthTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private LawKnowledgeService lawKnowledgeService;

    @Test
    void deleteWithoutTokenReturns401() throws Exception {
        mockMvc.perform(delete("/api/v1/knowledge/documents/1")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void deleteAsUserReturns403() throws Exception {
        when(userDetailsService.loadById(2L)).thenReturn(principal(2L, "user", "USER"));

        mockMvc.perform(delete("/api/v1/knowledge/documents/1")
                        .header("Authorization", "Bearer " + jwtService.generateToken(2L, "user", "USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void deleteAsAdminReturns200() throws Exception {
        when(userDetailsService.loadById(1L)).thenReturn(principal(1L, "admin", "ADMIN"));
        doNothing().when(lawKnowledgeService).delete(1L);

        mockMvc.perform(delete("/api/v1/knowledge/documents/1")
                        .header("Authorization", "Bearer " + jwtService.generateToken(1L, "admin", "ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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
