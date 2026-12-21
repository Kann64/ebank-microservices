package com.mourad.ebankservice;

import com.mourad.ebankservice.security.KeycloakRolesConverter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class SecurityTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void dataIsForAdvisersAndServices() throws Exception {
        mvc.perform(get("/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/accounts").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/accounts").with(role("CONSEILLER"))).andExpect(status().isOk());
        mvc.perform(get("/accounts").with(role("SERVICE"))).andExpect(status().isOk());
        mvc.perform(post("/accounts/1/operations")).andExpect(status().isUnauthorized());
        mvc.perform(post("/accounts/1/operations").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/accounts/1/operations").with(role("CLIENT"))).andExpect(status().isForbidden());
    }

    @Test
    void mcpToolsAreForServicesOnly() throws Exception {
        mvc.perform(post("/mcp")).andExpect(status().isUnauthorized());
        mvc.perform(post("/mcp").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/mcp").with(role("CONSEILLER"))).andExpect(status().isForbidden());
    }

    private static RequestPostProcessor role(String role) {
        return jwt()
                .jwt(token -> token.claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(new KeycloakRolesConverter());
    }
}
