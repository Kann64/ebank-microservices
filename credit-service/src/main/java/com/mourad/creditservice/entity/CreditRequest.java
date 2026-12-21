package com.mourad.creditservice.entity;

import com.mourad.creditservice.exception.AlreadyDecidedException;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED) @AllArgsConstructor(access = AccessLevel.PRIVATE) @Builder
public class CreditRequest {
    @Id @GeneratedValue
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String reference;

    /** Keycloak user id (the token's "sub" claim), never a value sent by the caller. */
    @Column(nullable = false, updatable = false)
    private String customerId;
    @Column(updatable = false)
    private String customerName;

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, updatable = false)
    private int durationMonths;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Set for Telegram: identifies one confirmation, so that a repeated call is recognised. */
    @Column(unique = true, updatable = false)
    private String confirmationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CreditStatus status;
    private Instant decidedAt;
    private String decidedBy;
    @Column(length = 500)
    private String decisionReason;

    /** Makes the second of two simultaneous decisions fail instead of overwriting the first. */
    @Version
    private Long version;

    public void decide(Decision decision, String reason, String adviserId, Instant when) {
        if (status != CreditStatus.PENDING) {
            throw new AlreadyDecidedException(reference);
        }
        status = decision.status();
        decisionReason = reason;
        decidedBy = adviserId;
        decidedAt = when;
    }
}
