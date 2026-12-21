package com.mourad.ebankbot.telegram;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Implementation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreditToolsTests {
    private static final CreditDrafts.Draft DRAFT =
            new CreditDrafts.Draft("draft-1", 1, new BigDecimal("50000"), 48, Instant.MAX);

    private final McpSyncClient customer = client("customer");
    private final McpSyncClient credit = client("credit");
    private CreditTools tools;

    @BeforeEach
    void create() {
        tools = new CreditTools(List.of(customer, credit));
    }

    @Test
    void repeatsACallOnceWithTheSameConfirmationId() {
        when(credit.callTool(any()))
                .thenThrow(new RuntimeException("MCP session with server terminated"))
                .thenReturn(result("{\"reference\": \"CR-1\", \"error\": null}", false));

        assertThat(tools.submit(DRAFT).reference()).isEqualTo("CR-1");

        CallToolRequest expected = new CallToolRequest("submitCreditRequest", Map.of("telegramUserId", 1L,
                "amount", new BigDecimal("50000"), "durationMonths", 48, "confirmationId", "draft-1"));
        verify(credit, times(2)).callTool(expected);
        verify(customer, never()).callTool(any());
    }

    @Test
    void givesUpAfterTheSecondFailure() {
        when(credit.callTool(any())).thenThrow(new RuntimeException("Connection refused"));

        assertThatThrownBy(() -> tools.submit(DRAFT)).hasMessage("Connection refused");
        verify(credit, times(2)).callTool(any());
    }

    @Test
    void aFailedToolIsATechnicalErrorAndIsNotRepeated() {
        when(credit.callTool(any())).thenReturn(result("Database is closed", true));

        assertThatThrownBy(() -> tools.submit(DRAFT)).isInstanceOf(IllegalStateException.class);
        verify(credit, times(1)).callTool(any());
    }

    @Test
    void readsTheRequestsOfCreditService() {
        when(credit.callTool(any())).thenReturn(result("""
                {"total": 1, "latest": [{"reference": "CR-1", "customerName": "imane", "amount": 50000.00,
                 "durationMonths": 48, "channel": "ANGULAR", "status": "ACCEPTED", "createdAt": "2026-12-21T10:00:00Z",
                 "decidedAt": "2026-12-22T10:00:00Z", "decisionReason": "Good file"}], "error": null}""", false));

        CreditTools.RequestsResult found = tools.findRequests(1);

        verify(credit).callTool(new CallToolRequest("findTelegramCreditRequests", Map.of("telegramUserId", 1L)));
        assertThat(found.latest()).singleElement().satisfies(request -> {
            assertThat(request.status()).isEqualTo("ACCEPTED");
            assertThat(request.decidedAt()).isEqualTo("2026-12-22T10:00:00Z");
        });
    }

    private static CallToolResult result(String text, boolean error) {
        return CallToolResult.builder().addTextContent(text).isError(error).build();
    }

    private static McpSyncClient client(String connection) {
        McpSyncClient client = mock();
        when(client.getClientInfo()).thenReturn(new Implementation("spring-ai-mcp-client - " + connection, "1"));
        return client;
    }
}
