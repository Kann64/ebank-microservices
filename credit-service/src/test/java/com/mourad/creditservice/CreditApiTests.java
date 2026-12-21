package com.mourad.creditservice;

import com.jayway.jsonpath.JsonPath;
import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.CreditRequest;
import com.mourad.creditservice.entity.CreditStatus;
import com.mourad.creditservice.entity.Decision;
import com.mourad.creditservice.repository.CreditRequestRepository;
import com.mourad.creditservice.security.KeycloakRolesConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CreditApiTests {
    private static final RequestPostProcessor IMANE = user("imane-id", "imane", "CLIENT");
    private static final RequestPostProcessor YASSINE = user("yassine-id", "yassine", "CLIENT");
    private static final RequestPostProcessor ADVISER = user("adviser-id", "adviser", "CONSEILLER");
    private static final String VALID = "{\"amount\": 50000, \"durationMonths\": 48}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private CreditRequestRepository repository;

    @BeforeEach
    void emptyDatabase() {
        repository.deleteAll();
    }

    @Test
    void submittedRequestIsPendingWithAReferenceAndBelongsToTheTokenUser() throws Exception {
        mvc.perform(post("/credits").with(IMANE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(matchesPattern("CR-\\d{4}-[0-9A-F]{8}")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.channel").value("ANGULAR"))
                .andExpect(jsonPath("$.customerName").value("imane"));

        assertThat(repository.findAll()).singleElement()
                .extracting(CreditRequest::getCustomerId).isEqualTo("imane-id");
    }

    @Test
    void identityAndStatusSentInTheBodyAreIgnored() throws Exception {
        mvc.perform(post("/credits").with(IMANE).contentType(MediaType.APPLICATION_JSON).content("""
                        {"amount": 50000, "durationMonths": 48, "customerId": "yassine-id", "status": "ACCEPTED"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThat(repository.findAll()).singleElement()
                .extracting(CreditRequest::getCustomerId).isEqualTo("imane-id");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"amount\": 999, \"durationMonths\": 48}",
            "{\"amount\": 1000001, \"durationMonths\": 48}",
            "{\"amount\": 5000.123, \"durationMonths\": 48}",
            "{\"amount\": 50000, \"durationMonths\": 5}",
            "{\"amount\": 50000, \"durationMonths\": 361}",
            "{\"amount\": \"lots\", \"durationMonths\": 48}"})
    void invalidRequestIsRejectedAndNotStored(String body) throws Exception {
        mvc.perform(post("/credits").with(IMANE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        assertThat(repository.count()).isZero();
    }

    @Test
    void clientSeesOnlyTheirOwnRequests() throws Exception {
        String reference = submit(IMANE);
        submit(YASSINE);

        mvc.perform(get("/credits/mine").with(IMANE))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].reference").value(reference));
        mvc.perform(get("/credits/{ref}", reference).with(IMANE)).andExpect(status().isOk());
        mvc.perform(get("/credits/{ref}", reference).with(YASSINE)).andExpect(status().isForbidden());
        mvc.perform(get("/credits/{ref}", reference).with(ADVISER)).andExpect(status().isOk());
    }

    @Test
    void clientCannotUseAdviserEndpoints() throws Exception {
        String reference = submit(IMANE);

        mvc.perform(get("/credits").with(IMANE)).andExpect(status().isForbidden());
        mvc.perform(get("/credits/stats").with(IMANE)).andExpect(status().isForbidden());
        decide(reference, IMANE, "ACCEPTED", "I approve myself").andExpect(status().isForbidden());

        assertThat(repository.findByReference(reference).orElseThrow().getStatus()).isEqualTo(CreditStatus.PENDING);
    }

    @Test
    void anonymousAndRolelessUsersAreRejected() throws Exception {
        mvc.perform(get("/credits/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/credits/mine").with(user("x", "x"))).andExpect(status().isForbidden());
        mvc.perform(post("/credits").with(ADVISER).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isForbidden());
    }

    @Test
    void decisionIsStoredAndCannotBeChanged() throws Exception {
        String reference = submit(IMANE);

        decide(reference, ADVISER, "REFUSED", "Income too low")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSED"));
        decide(reference, ADVISER, "ACCEPTED", "Changed my mind").andExpect(status().isConflict());

        mvc.perform(get("/credits/{ref}", reference).with(IMANE))
                .andExpect(jsonPath("$.status").value("REFUSED"))
                .andExpect(jsonPath("$.decisionReason").value("Income too low"));
    }

    @Test
    void decisionNeedsAReasonAndAValidOutcome() throws Exception {
        String reference = submit(IMANE);

        decide(reference, ADVISER, "ACCEPTED", "  ").andExpect(status().isBadRequest());
        decide(reference, ADVISER, "PENDING", "Later").andExpect(status().isBadRequest());
        decide("CR-0000-UNKNOWN", ADVISER, "ACCEPTED", "Fine").andExpect(status().isNotFound());
    }

    @Test
    void simultaneousDecisionsDoNotOverwriteEachOther() throws Exception {
        String reference = submit(IMANE);
        CreditRequest first = repository.findByReference(reference).orElseThrow();
        CreditRequest second = repository.findByReference(reference).orElseThrow();

        first.decide(Decision.ACCEPTED, "Good file", "adviser-1", Instant.now());
        repository.saveAndFlush(first);
        second.decide(Decision.REFUSED, "Bad file", "adviser-2", Instant.now());

        assertThatThrownBy(() -> repository.saveAndFlush(second))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void adviserListCanBeFilteredByStatus() throws Exception {
        String decided = submit(IMANE);
        String pending = submit(YASSINE);
        decide(decided, ADVISER, "ACCEPTED", "Good file");

        mvc.perform(get("/credits").with(ADVISER)).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/credits").param("status", "PENDING").with(ADVISER))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].reference").value(pending));
    }

    @Test
    void statsCoverBothChannelsAndFilterOnSubmissionDate() throws Exception {
        store("A", Channel.ANGULAR, "2026-03-01T00:00", null, null);
        store("B", Channel.ANGULAR, "2026-03-10T12:00", Decision.ACCEPTED, 60L);
        store("C", Channel.TELEGRAM, "2026-03-31T23:59", Decision.REFUSED, 120L);
        store("D", Channel.TELEGRAM, "2026-04-01T00:00", Decision.ACCEPTED, 6000L);

        mvc.perform(get("/credits/stats").param("from", "2026-03-01").param("to", "2026-03-31").with(ADVISER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(1))
                .andExpect(jsonPath("$.accepted").value(1))
                .andExpect(jsonPath("$.refused").value(1))
                .andExpect(jsonPath("$.averageDecisionSeconds").value(90.0));
        mvc.perform(get("/credits/stats").with(ADVISER))
                .andExpect(jsonPath("$.accepted").value(2))
                .andExpect(jsonPath("$.averageDecisionSeconds").value(2060.0));
        mvc.perform(get("/credits/stats").param("from", "2027-01-01").with(ADVISER))
                .andExpect(jsonPath("$.pending").value(0))
                .andExpect(jsonPath("$.averageDecisionSeconds").value(nullValue()));
    }

    private String submit(RequestPostProcessor client) throws Exception {
        String body = mvc.perform(post("/credits").with(client).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.reference");
    }

    private ResultActions decide(
            String reference, RequestPostProcessor user, String decision, String reason) throws Exception {
        return mvc.perform(post("/credits/{ref}/decision", reference).with(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\": \"%s\", \"reason\": \"%s\"}".formatted(decision, reason)));
    }

    private void store(String reference, Channel channel, String submittedAt, Decision decision, Long secondsToDecide) {
        Instant created = LocalDateTime.parse(submittedAt).atZone(ZoneId.systemDefault()).toInstant();
        CreditRequest request = CreditRequest.builder()
                .reference(reference).customerId("imane-id").channel(channel)
                .amount(new BigDecimal("50000")).durationMonths(48)
                .status(CreditStatus.PENDING).createdAt(created)
                .build();
        if (decision != null) {
            request.decide(decision, "Test", "adviser-id", created.plusSeconds(secondsToDecide));
        }
        repository.save(request);
    }

    /** Roles go through the real converter, in the shape Keycloak sends them. */
    private static RequestPostProcessor user(String id, String name, String... roles) {
        return jwt()
                .jwt(token -> token.subject(id)
                        .claim("preferred_username", name)
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(new KeycloakRolesConverter());
    }
}
