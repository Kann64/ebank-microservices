package com.mourad.creditservice;

import com.jayway.jsonpath.JsonPath;
import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.CreditRequest;
import com.mourad.creditservice.entity.TelegramLinkCode;
import com.mourad.creditservice.mcp.TelegramMcpTools;
import com.mourad.creditservice.repository.CreditRequestRepository;
import com.mourad.creditservice.repository.TelegramLinkCodeRepository;
import com.mourad.creditservice.repository.TelegramLinkRepository;
import com.mourad.creditservice.security.KeycloakRolesConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TelegramTests {
    private static final RequestPostProcessor IMANE = user("imane-id", "imane", "CLIENT");
    private static final RequestPostProcessor YASSINE = user("yassine-id", "yassine", "CLIENT");
    private static final BigDecimal AMOUNT = new BigDecimal("50000");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private TelegramMcpTools tools;
    @Autowired
    private CreditRequestRepository requests;
    @Autowired
    private TelegramLinkRepository links;
    @Autowired
    private TelegramLinkCodeRepository codes;

    @BeforeEach
    void emptyDatabase() {
        requests.deleteAll();
        links.deleteAll();
        codes.deleteAll();
    }

    @Test
    void codeFromTheLoggedInSessionLinksTheTelegramAccount() throws Exception {
        mvc.perform(get("/telegram-link").with(IMANE)).andExpect(jsonPath("$.linkedAt").value(nullValue()));
        assertThat(tools.findTelegramCustomer(1L).customerName()).isNull();

        assertThat(tools.linkTelegramAccount(1L, createCode(IMANE)).customerName()).isEqualTo("imane");

        assertThat(tools.findTelegramCustomer(1L).customerName()).isEqualTo("imane");
        mvc.perform(get("/telegram-link").with(IMANE)).andExpect(jsonPath("$.linkedAt").value(notNullValue()));
        mvc.perform(get("/telegram-link").with(YASSINE)).andExpect(jsonPath("$.linkedAt").value(nullValue()));
    }

    @Test
    void codeWorksOnceAndOnlyTheLatestOne() throws Exception {
        String replaced = createCode(IMANE);
        String code = createCode(IMANE);

        assertThat(tools.linkTelegramAccount(1L, replaced).error()).contains("unknown");
        assertThat(tools.linkTelegramAccount(1L, code).error()).isNull();
        assertThat(tools.linkTelegramAccount(2L, code).error()).contains("already used");
        assertThat(links.count()).isEqualTo(1);
    }

    @Test
    void expiredCodeIsRefused() {
        codes.save(new TelegramLinkCode("old", "imane-id", "imane", Instant.now().minusSeconds(1)));

        assertThat(tools.linkTelegramAccount(1L, "old").error()).contains("expired");
        assertThat(links.count()).isZero();
    }

    @Test
    void existingLinkIsNeverReplacedByAnotherClientsCode() throws Exception {
        tools.linkTelegramAccount(1L, createCode(IMANE));

        assertThat(tools.linkTelegramAccount(1L, createCode(YASSINE)).error()).contains("already linked");
        assertThat(tools.findTelegramCustomer(1L).customerName()).isEqualTo("imane");
        mvc.perform(post("/telegram-link/code").with(IMANE)).andExpect(status().isConflict());
    }

    @Test
    void unlinkingStopsTelegramSubmissions() throws Exception {
        tools.linkTelegramAccount(1L, createCode(IMANE));
        mvc.perform(delete("/telegram-link").with(IMANE)).andExpect(status().isNoContent());

        assertThat(tools.submitCreditRequest(1L, AMOUNT, 48, "c1").error()).contains("not linked");
        assertThat(requests.count()).isZero();
        assertThat(tools.linkTelegramAccount(1L, createCode(YASSINE)).customerName()).isEqualTo("yassine");
    }

    @Test
    void telegramRequestBelongsToTheLinkedClientAndShowsInAngular() throws Exception {
        tools.linkTelegramAccount(1L, createCode(IMANE));

        String reference = tools.submitCreditRequest(1L, AMOUNT, 48, "c1").reference();

        assertThat(requests.findAll()).singleElement().satisfies(request -> {
            assertThat(request.getCustomerId()).isEqualTo("imane-id");
            assertThat(request.getChannel()).isEqualTo(Channel.TELEGRAM);
        });
        mvc.perform(get("/credits/mine").with(IMANE)).andExpect(jsonPath("$[0].reference").value(reference));
        mvc.perform(get("/credits/{ref}", reference).with(YASSINE)).andExpect(status().isForbidden());
    }

    @Test
    void repeatedConfirmationCreatesOneRequest() throws Exception {
        tools.linkTelegramAccount(1L, createCode(IMANE));

        String first = tools.submitCreditRequest(1L, AMOUNT, 48, "c1").reference();
        assertThat(tools.submitCreditRequest(1L, AMOUNT, 48, "c1").reference()).isEqualTo(first);
        assertThat(tools.submitCreditRequest(1L, AMOUNT, 48, "c2").reference()).isNotEqualTo(first);
        assertThat(requests.findAll()).extracting(CreditRequest::getReference).hasSize(2);
    }

    @Test
    void telegramFollowsTheSameRulesAsAngular() throws Exception {
        tools.linkTelegramAccount(1L, createCode(IMANE));

        assertThat(tools.checkCreditRequest(AMOUNT, 48).error()).isNull();
        assertThat(tools.checkCreditRequest(BigDecimal.TEN, 2).error())
                .isEqualTo("The amount must be at least 1000; The duration must be at least 6 months");
        assertThat(tools.submitCreditRequest(1L, BigDecimal.TEN, 48, "c1").error()).contains("at least 1000");
        assertThat(requests.count()).isZero();
    }

    @Test
    void onlyClientsLinkAndOnlyServicesUseTheTools() throws Exception {
        RequestPostProcessor adviser = user("adviser-id", "adviser", "CONSEILLER");

        mvc.perform(post("/telegram-link/code")).andExpect(status().isUnauthorized());
        mvc.perform(post("/telegram-link/code").with(adviser)).andExpect(status().isForbidden());
        mvc.perform(post("/mcp")).andExpect(status().isUnauthorized());
        mvc.perform(post("/mcp").with(IMANE)).andExpect(status().isForbidden());
        mvc.perform(post("/mcp").with(adviser)).andExpect(status().isForbidden());
    }

    private String createCode(RequestPostProcessor client) throws Exception {
        String body = mvc.perform(post("/telegram-link/code").with(client))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.code");
    }

    private static RequestPostProcessor user(String id, String name, String role) {
        return jwt()
                .jwt(token -> token.subject(id)
                        .claim("preferred_username", name)
                        .claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(new KeycloakRolesConverter());
    }
}
