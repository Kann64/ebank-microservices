package com.mourad.ebankservice;

import com.mourad.ebankservice.dto.OperationRequest;
import com.mourad.ebankservice.entity.BankAccount;
import com.mourad.ebankservice.entity.OperationType;
import com.mourad.ebankservice.event.OperationEvent;
import com.mourad.ebankservice.event.OperationPublisher;
import com.mourad.ebankservice.exception.InsufficientBalanceException;
import com.mourad.ebankservice.repository.AccountOperationRepository;
import com.mourad.ebankservice.repository.BankAccountRepository;
import com.mourad.ebankservice.service.OperationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OperationTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private OperationService operationService;
    @Autowired
    private OperationPublisher publisher;
    @Autowired
    private BankAccountRepository accounts;
    @Autowired
    private AccountOperationRepository operations;
    @MockitoBean
    private KafkaTemplate<String, OperationEvent> kafka;

    @BeforeEach
    void oneAccountWith100() {
        operations.deleteAll();
        accounts.save(BankAccount.builder().id("A").balance(new BigDecimal("100.00")).customerId(1).build());
    }

    @Test
    void operationsChangeTheBalanceAndAreListedLatestFirst() throws Exception {
        send("{\"type\": \"CREDIT\", \"amount\": 50.25, \"description\": \"Salary\"}").andExpect(status().isCreated());
        send("{\"type\": \"DEBIT\", \"amount\": 150.25}").andExpect(status().isCreated());

        assertThat(balance()).isEqualByComparingTo("0");
        mvc.perform(get("/accounts/A/operations").with(adviser()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].type").value("DEBIT"))
                .andExpect(jsonPath("$[1].amount").value(50.25))
                .andExpect(jsonPath("$[1].description").value("Salary"));
    }

    @Test
    void debitAboveTheBalanceChangesNothing() throws Exception {
        send("{\"type\": \"DEBIT\", \"amount\": 100.01}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The balance of this account is too low for this debit"));

        assertThat(balance()).isEqualByComparingTo("100");
        assertThat(operations.count()).isZero();
    }

    @Test
    void invalidOperationsAreExplained() throws Exception {
        send("{\"type\": \"CREDIT\", \"amount\": -5}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The amount must be at least 0.01"));
        send("{\"type\": \"CREDIT\", \"amount\": 1.234}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The amount can have at most 2 decimals"));
        send("{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The amount is required; The type is required"));
        send("{\"type\": \"GIFT\", \"amount\": 5}").andExpect(status().isBadRequest());
        assertThat(operations.count()).isZero();
    }

    @Test
    void unknownAccountIsNotFound() throws Exception {
        mvc.perform(get("/accounts/none").with(adviser())).andExpect(status().isNotFound());
        mvc.perform(get("/accounts/none/operations").with(adviser())).andExpect(status().isNotFound());
        mvc.perform(post("/accounts/none/operations").with(adviser()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\": \"CREDIT\", \"amount\": 5}")).andExpect(status().isNotFound());
    }

    @Test
    void simultaneousDebitsNeverOverdrawTheAccount() throws Exception {
        Callable<Boolean> debit = () -> {
            try {
                operationService.record("A", new OperationRequest(OperationType.DEBIT, new BigDecimal("30"), null));
                return true;
            } catch (InsufficientBalanceException e) {
                return false;
            }
        };
        int accepted = 0;
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            for (Future<Boolean> result : threads.invokeAll(IntStream.range(0, 8).mapToObj(i -> debit).toList())) {
                accepted += result.get() ? 1 : 0;
            }
        }
        assertThat(accepted).isEqualTo(3);
        assertThat(balance()).isEqualByComparingTo("10");
        assertThat(operations.count()).isEqualTo(3);
    }

    @Test
    void eachOperationIsPublishedOnceInOrder() {
        when(kafka.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));
        record("1");
        record("2");

        publisher.publishPending();
        publisher.publishPending();

        assertThat(sent(2)).extracting(event -> event.amount().intValue()).containsExactly(1, 2);
    }

    @Test
    void outageDelaysTheEventsWithoutLosingOrReorderingThem() {
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("down")))
                .thenThrow(new KafkaException("no metadata"))
                .thenReturn(CompletableFuture.completedFuture(null));
        record("1");
        record("2");

        publisher.publishPending();
        publisher.publishPending();
        publisher.publishPending();

        List<OperationEvent> events = sent(4);
        assertThat(events).extracting(event -> event.amount().intValue()).containsExactly(1, 1, 1, 2);
        assertThat(events.subList(0, 3)).extracting(OperationEvent::eventId).containsOnly(events.getFirst().eventId());
        assertThat(operations.findTop100ByPublishedFalseOrderById()).isEmpty();
    }

    @Test
    void refusedOperationIsNotPublished() throws Exception {
        send("{\"type\": \"DEBIT\", \"amount\": 5000}").andExpect(status().isConflict());

        publisher.publishPending();

        verify(kafka, never()).send(anyString(), anyString(), any());
    }

    private void record(String amount) {
        operationService.record("A", new OperationRequest(OperationType.CREDIT, new BigDecimal(amount), null));
    }

    private List<OperationEvent> sent(int count) {
        ArgumentCaptor<OperationEvent> events = ArgumentCaptor.captor();
        verify(kafka, times(count)).send(eq("bank-operations"), eq("A"), events.capture());
        return events.getAllValues();
    }

    private BigDecimal balance() {
        return accounts.findById("A").orElseThrow().getBalance();
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post("/accounts/A/operations").with(adviser())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor adviser() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSEILLER"));
    }
}
