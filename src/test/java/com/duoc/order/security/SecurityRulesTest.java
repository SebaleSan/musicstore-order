package com.duoc.order.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.duoc.order.controller.StatusController;

@WebMvcTest(controllers = StatusController.class, properties = {
        "jwt.secret=test-secret-with-at-least-32-bytes!!",
        "jwt.issuer=musicstore-user"
})
@Import({SecurityConfig.class, JwtConfig.class})
@DisplayName("Security rules with JWT")
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    private RequestPostProcessor userToken;
    private RequestPostProcessor adminToken;

    @BeforeEach
    void setUp() {
        userToken = jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
        adminToken = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    @Test
    @DisplayName("Should expose the status endpoint without a token")
    void shouldExposeStatusWithoutToken() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Should not read without a token")
    void shouldNotReadWithoutToken() throws Exception {
        mockMvc.perform(get("/api/items"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/items"));
    }

    @Test
    @DisplayName("Should not accept an invalid token")
    void shouldNotAcceptInvalidToken() throws Exception {
        mockMvc.perform(get("/api/items").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Should let a USER token read")
    void shouldLetUserRead() throws Exception {
        mockMvc.perform(get("/api/items").with(userToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Should not let a USER token write")
    void shouldNotLetUserWrite() throws Exception {
        mockMvc.perform(post("/api/items").with(userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/api/items"));
    }

    @Test
    @DisplayName("Should let an ADMIN token write")
    void shouldLetAdminWrite() throws Exception {
        mockMvc.perform(post("/api/items").with(adminToken))
                .andExpect(status().isNotFound());
    }
}
