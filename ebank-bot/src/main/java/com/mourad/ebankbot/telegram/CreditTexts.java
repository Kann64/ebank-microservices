package com.mourad.ebankbot.telegram;

import com.mourad.ebankbot.telegram.CreditTools.CreditRequest;
import com.mourad.ebankbot.telegram.CreditTools.RequestsResult;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

/** How amounts and credit requests are written in Telegram. */
final class CreditTexts {
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneId.systemDefault());

    private CreditTexts() {
    }

    static String amount(BigDecimal amount) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH)).format(amount);
    }

    static String requests(RequestsResult result) {
        if (result.error() != null) {
            return result.error();
        }
        if (result.latest().isEmpty()) {
            return "You have no credit request yet.";
        }
        int shown = result.latest().size();
        String title = shown == result.total() ? "Your credit requests:"
                : "Your %d latest credit requests, out of %d. The others are in your E-Bank space."
                .formatted(shown, result.total());
        return title + "\n\n" + result.latest().stream().map(CreditTexts::request).collect(Collectors.joining("\n\n"));
    }

    private static String request(CreditRequest request) {
        String text = "%s\n%s over %d months, submitted on %s (%s)\nStatus: %s".formatted(
                request.reference(), amount(request.amount()), request.durationMonths(), day(request.createdAt()),
                "TELEGRAM".equals(request.channel()) ? "Telegram" : "web", status(request));
        return request.decisionReason() == null ? text : text + "\nReason: " + request.decisionReason();
    }

    private static String status(CreditRequest request) {
        return switch (request.status()) {
            case "PENDING" -> "pending";
            case "ACCEPTED" -> "accepted on " + day(request.decidedAt());
            case "REFUSED" -> "refused on " + day(request.decidedAt());
            default -> request.status();
        };
    }

    private static String day(Instant instant) {
        return DAY.format(instant);
    }
}
