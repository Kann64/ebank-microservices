package com.mourad.creditservice.mcp;

import com.mourad.creditservice.dto.CreditApplication;
import com.mourad.creditservice.dto.CreditRequestView;
import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.TelegramLink;
import com.mourad.creditservice.exception.ApiExceptionHandler;
import com.mourad.creditservice.exception.TelegramLinkException;
import com.mourad.creditservice.service.CreditService;
import com.mourad.creditservice.service.TelegramLinkService;
import jakarta.validation.ConstraintViolationException;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * What the Telegram bot can do. The caller must take telegramUserId from the update sent
 * by Telegram, never from the conversation: it is what identifies the client.
 * <p>
 * Expected refusals are returned in "error", with a message for the client. A failed tool
 * call therefore always means a technical problem.
 */
@Component
public class TelegramMcpTools {
    private static final String NOT_LINKED = "This Telegram account is not linked to an E-Bank client.";
    /** What fits in one Telegram message; the E-Bank space shows the others. */
    private static final int LATEST = 5;

    private final CreditService creditService;
    private final TelegramLinkService telegramLinks;

    public TelegramMcpTools(CreditService creditService, TelegramLinkService telegramLinks) {
        this.creditService = creditService;
        this.telegramLinks = telegramLinks;
    }

    /** customerName is null when the Telegram account is not linked. */
    public record LinkResult(String customerName, String error) {
    }

    public record CheckResult(String error) {
    }

    public record SubmitResult(String reference, String error) {
    }

    /** total also counts the requests that are too old to be in latest. */
    public record RequestsResult(int total, List<CreditRequestView> latest, String error) {
    }

    @McpTool(description = "Find the E-Bank client linked to a Telegram account")
    public LinkResult findTelegramCustomer(
            @McpToolParam(description = "Telegram user id, from the Telegram update") Long telegramUserId) {
        return new LinkResult(telegramLinks.findByTelegramUser(telegramUserId)
                .map(TelegramLink::getCustomerName).orElse(null), null);
    }

    @McpTool(description = "Link a Telegram account to the E-Bank client who created the code")
    public LinkResult linkTelegramAccount(
            @McpToolParam(description = "Telegram user id, from the Telegram update") Long telegramUserId,
            @McpToolParam(description = "Single-use code created in the E-Bank space") String code) {
        try {
            return new LinkResult(telegramLinks.link(telegramUserId, code).getCustomerName(), null);
        } catch (TelegramLinkException e) {
            return new LinkResult(null, e.getMessage());
        }
    }

    @McpTool(description = "Check the amount and duration of a credit request without submitting it")
    public CheckResult checkCreditRequest(
            @McpToolParam(description = "Amount of the credit") BigDecimal amount,
            @McpToolParam(description = "Duration in months") Integer durationMonths) {
        try {
            creditService.check(new CreditApplication(amount, durationMonths));
            return new CheckResult(null);
        } catch (ConstraintViolationException e) {
            return new CheckResult(ApiExceptionHandler.describe(e));
        }
    }

    @McpTool(description = "Submit a credit request that the client has explicitly confirmed")
    public SubmitResult submitCreditRequest(
            @McpToolParam(description = "Telegram user id, from the Telegram update") Long telegramUserId,
            @McpToolParam(description = "Amount of the credit") BigDecimal amount,
            @McpToolParam(description = "Duration in months") Integer durationMonths,
            @McpToolParam(description = "Id of the confirmation; repeating it never creates a second request")
            String confirmationId) {
        Optional<TelegramLink> link = telegramLinks.findByTelegramUser(telegramUserId);
        if (link.isEmpty()) {
            return new SubmitResult(null, NOT_LINKED);
        }
        try {
            return new SubmitResult(creditService.submitOnce(confirmationId, link.get().getCustomerId(),
                    link.get().getCustomerName(), Channel.TELEGRAM,
                    new CreditApplication(amount, durationMonths)).reference(), null);
        } catch (ConstraintViolationException e) {
            return new SubmitResult(null, ApiExceptionHandler.describe(e));
        }
    }

    @McpTool(description = "List the latest credit requests of a client, from Angular and Telegram, with their status")
    public RequestsResult findTelegramCreditRequests(
            @McpToolParam(description = "Telegram user id, from the Telegram update") Long telegramUserId) {
        return telegramLinks.findByTelegramUser(telegramUserId)
                .map(link -> creditService.findByCustomer(link.getCustomerId()))
                .map(requests -> new RequestsResult(requests.size(), requests.stream().limit(LATEST).toList(), null))
                .orElseGet(() -> new RequestsResult(0, List.of(), NOT_LINKED));
    }
}
