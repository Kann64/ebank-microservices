package com.mourad.ebankbot.telegram;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Calls the MCP tools of credit-service from code. They are not offered to the language
 * model (see McpToolsConfig), so it can neither choose a Telegram id nor submit a request.
 */
@Component
@TelegramEnabled
class CreditTools {
    private static final Logger log = LoggerFactory.getLogger(CreditTools.class);

    private final McpSyncClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    CreditTools(List<McpSyncClient> clients) {
        this.client = clients.stream()
                .filter(c -> McpToolsConfig.isCreditConnection(c.getClientInfo()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("The MCP connection \"credit\" is not configured"));
    }

    record LinkResult(String customerName, String error) {
    }

    record CheckResult(String error) {
    }

    record SubmitResult(String reference, String error) {
    }

    record CreditRequest(String reference, BigDecimal amount, int durationMonths, String channel, String status,
                         Instant createdAt, Instant decidedAt, String decisionReason) {
    }

    /** total also counts the requests that are too old to be in latest. */
    record RequestsResult(int total, List<CreditRequest> latest, String error) {
    }

    /** Name of the linked client, or null. */
    String findCustomer(long telegramUserId) {
        return call("findTelegramCustomer", Map.of("telegramUserId", telegramUserId), LinkResult.class).customerName();
    }

    LinkResult link(long telegramUserId, String code) {
        return call("linkTelegramAccount", Map.of("telegramUserId", telegramUserId, "code", code), LinkResult.class);
    }

    /** What is wrong with these values, or null. */
    String check(BigDecimal amount, int durationMonths) {
        return call("checkCreditRequest", Map.of("amount", amount, "durationMonths", durationMonths),
                CheckResult.class).error();
    }

    SubmitResult submit(CreditDrafts.Draft draft) {
        return call("submitCreditRequest", Map.of(
                "telegramUserId", draft.telegramUserId(),
                "amount", draft.amount(),
                "durationMonths", draft.durationMonths(),
                "confirmationId", draft.id()), SubmitResult.class);
    }

    RequestsResult findRequests(long telegramUserId) {
        return call("findTelegramCreditRequests", Map.of("telegramUserId", telegramUserId), RequestsResult.class);
    }

    private <T> T call(String tool, Map<String, Object> arguments, Class<T> type) {
        McpSchema.CallToolResult result = callTwice(new McpSchema.CallToolRequest(tool, arguments));
        String text = result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(content -> ((McpSchema.TextContent) content).text())
                .findFirst().orElse("");
        if (Boolean.TRUE.equals(result.isError())) {
            throw new IllegalStateException("MCP tool " + tool + " failed: " + text);
        }
        return json.readValue(text, type);
    }

    /**
     * After a restart of credit-service, the first call fails because the MCP session is gone,
     * and the client opens a new one. Repeating is safe: a request is recognised by its
     * confirmation id, and a link code works once.
     */
    private McpSchema.CallToolResult callTwice(McpSchema.CallToolRequest request) {
        try {
            return client.callTool(request);
        } catch (RuntimeException e) {
            log.info("MCP call {} failed, trying once more: {}", request.name(), e.getMessage());
            return client.callTool(request);
        }
    }
}
