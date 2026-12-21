package com.mourad.ebankbot.telegram;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Requests waiting for the client's confirmation, at most one per client. They only live
 * in memory: an interrupted conversation leaves nothing in credit-service.
 */
@Component
@TelegramEnabled
class CreditDrafts {
    private final Map<Long, Draft> drafts = new ConcurrentHashMap<>();
    private final Duration lifetime;

    @Autowired
    CreditDrafts() {
        this(Duration.ofMinutes(15));
    }

    CreditDrafts(Duration lifetime) {
        this.lifetime = lifetime;
    }

    /** The id also serves as confirmation id, so submitting the same draft twice creates one request. */
    record Draft(String id, long telegramUserId, BigDecimal amount, int durationMonths, Instant expiresAt) {
    }

    /** Replaces the client's previous draft, whose buttons stop working. */
    Draft create(long telegramUserId, BigDecimal amount, int durationMonths) {
        Draft draft = new Draft(UUID.randomUUID().toString(), telegramUserId, amount, durationMonths,
                Instant.now().plus(lifetime));
        drafts.put(telegramUserId, draft);
        return draft;
    }

    /** The client's current draft, or null. */
    Draft current(long telegramUserId) {
        return drafts.get(telegramUserId);
    }

    /** Removes and returns the draft; null if it expired, was replaced, already used, or belongs to someone else. */
    Draft take(long telegramUserId, String id) {
        Draft draft = drafts.get(telegramUserId);
        if (draft == null || !draft.id().equals(id) || !drafts.remove(telegramUserId, draft)) {
            return null;
        }
        return draft.expiresAt().isAfter(Instant.now()) ? draft : null;
    }

    /** Puts a taken draft back after a technical failure, so that the client can try again. */
    void restore(Draft draft) {
        drafts.putIfAbsent(draft.telegramUserId(), draft);
    }

    boolean discard(long telegramUserId) {
        return drafts.remove(telegramUserId) != null;
    }
}
