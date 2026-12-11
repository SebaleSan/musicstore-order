package com.duoc.order.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
@Import({SecurityConfig.class, JwtConfig.class, ServiceTokenIssuer.class})
@DisplayName("Security rules with JWT")
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceTokenIssuer serviceTokens;

    private RequestPostProcessor adminToken;

    @BeforeEach
    void setUp() {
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
    @DisplayName("Should not read orders without a token")
    void shouldNotReadOrdersWithoutToken() throws Exception {
        mockMvc.perform(get("/api/orders/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/orders/mine"));
    }

    @Test
    @DisplayName("Should not accept an invalid token")
    void shouldNotAcceptInvalidToken() throws Exception {
        mockMvc.perform(get("/api/orders/mine").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Should not accept the order service token on the order endpoints")
    void shouldNotAcceptServiceTokenOnOrderEndpoints() throws Exception {
        mockMvc.perform(get("/api/orders/mine").header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.issue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should not allow operations outside the order endpoints, even for an admin")
    void shouldDenyOtherOperations() throws Exception {
        mockMvc.perform(delete("/api/orders/15").with(adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/api/orders/15"));
    }
}
