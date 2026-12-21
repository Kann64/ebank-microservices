package com.mourad.analyticsservice;

import com.mourad.analyticsservice.model.OperationStats;
import com.mourad.analyticsservice.security.KeycloakRolesConverter;
import com.mourad.analyticsservice.service.OperationStatsService;
import com.mourad.analyticsservice.service.OperationStatsView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The whole application, with Kafka Streams not started. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OperationStatsApiTests {
    @Autowired
    private MockMvc mvc;
    @MockitoSpyBean
    private OperationStatsService statsService;

    @Test
    void statisticsAreForAdvisersOnly() throws Exception {
        mvc.perform(get("/operation-stats")).andExpect(status().isUnauthorized());
        mvc.perform(get("/operation-stats").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/operation-stats").with(role("SERVICE"))).andExpect(status().isForbidden());
    }

    @Test
    void unavailableUntilKafkaStreamsRuns() throws Exception {
        mvc.perform(get("/operation-stats?starts=2026-12-21T10:00:00Z").with(role("CONSEILLER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("The statistics are not ready yet"));
    }

    @Test
    void answersWithTheRequestedSteps() throws Exception {
        OperationStats stats = new OperationStats(2, new BigDecimal("0.30"), new BigDecimal("100.10"));
        doReturn(new OperationStatsView(stats,
                List.of(new OperationStatsView.Step(Instant.parse("2026-12-21T11:00:00Z"), stats)),
                List.of(new OperationStatsView.AccountStats("A", stats))))
                .when(statsService).stats(List.of(Instant.parse("2026-12-21T10:00:00Z"), Instant.parse("2026-12-21T11:00:00Z")), "A");

        mvc.perform(get("/operation-stats?starts=2026-12-21T10:00:00.000Z,2026-12-21T11:00:00.000Z&accountId=A").with(role("CONSEILLER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.credits").value(100.10))
                .andExpect(jsonPath("$.steps[0].start").value("2026-12-21T11:00:00Z"))
                .andExpect(jsonPath("$.steps[0].stats.operations").value(2))
                .andExpect(jsonPath("$.accounts[0].accountId").value("A"));
        for (String wrong : List.of("", "?starts=", "?starts=yesterday")) {
            mvc.perform(get("/operation-stats" + wrong).with(role("CONSEILLER"))).andExpect(status().isBadRequest());
        }
    }

    private static RequestPostProcessor role(String role) {
        return jwt()
                .jwt(token -> token.claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(new KeycloakRolesConverter());
    }
}
