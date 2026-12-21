package com.mourad.creditservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

import java.time.Instant;

/** Which E-Bank client a Telegram account belongs to. One account each way. */
@Entity
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED) @AllArgsConstructor
public class TelegramLink {
    @Id
    private Long telegramUserId;
    /** Keycloak user id */
    @Column(nullable = false, unique = true)
    private String customerId;
    private String customerName;
    @Column(nullable = false)
    private Instant linkedAt;
}
