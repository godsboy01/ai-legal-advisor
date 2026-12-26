package com.winston.ailegaladvisor.modules.user.controller;

import com.winston.ailegaladvisor.modules.user.dto.UserResponse;
import com.winston.ailegaladvisor.modules.user.entity.User;
import com.winston.ailegaladvisor.modules.user.service.UserService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户管理接口鉴权：未登录 401，USER 403，ADMIN 放行。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserAuthTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private UserService userService;

    @Test
    void listWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/users").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void listAsUserReturns403() throws Exception {
        when(userDetailsService.loadById(2L)).thenReturn(principal(2L, "user", "USER"));

        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + jwtService.generateToken(2L, "user", "USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void listAsAdminReturns200() throws Exception {
        when(userDetailsService.loadById(1L)).thenReturn(principal(1L, "admin", "ADMIN"));
        when(userService.listUsers()).thenReturn(List.of());

        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + jwtService.generateToken(1L, "admin", "ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void createAsUserReturns403() throws Exception {
        when(userDetailsService.loadById(2L)).thenReturn(principal(2L, "user", "USER"));

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + jwtService.generateToken(2L, "user", "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"neo\",\"password\":\"secret\"}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void createAsAdminReturns200() throws Exception {
        when(userDetailsService.loadById(1L)).thenReturn(principal(1L, "admin", "ADMIN"));
        UserResponse created = new UserResponse();
        created.setId(9L);
        created.setUsername("neo");
        created.setRole("USER");
        when(userService.createUser(any())).thenReturn(created);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + jwtService.generateToken(1L, "admin", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"neo\",\"password\":\"secret\"}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value("neo"));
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
