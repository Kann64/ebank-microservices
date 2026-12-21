package com.mourad.ebankservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(indexes = {@Index(columnList = "accountId"), @Index(columnList = "published")})
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class AccountOperation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Unique everywhere, unlike id: lets consumers recognise an event they already received. */
    @Column(nullable = false, unique = true, updatable = false)
    private String eventId;
    @Column(nullable = false, updatable = false)
    private String accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OperationType type;
    @Column(nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(length = 100, updatable = false)
    private String description;
    @Column(nullable = false, updatable = false)
    private Instant date;
    /** Whether Kafka has acknowledged the event of this operation. */
    @Column(nullable = false)
    private boolean published;
}
