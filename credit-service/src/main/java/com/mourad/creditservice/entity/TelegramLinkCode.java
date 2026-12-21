package com.mourad.creditservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

import java.time.Instant;

/** Proof, created in a logged-in Angular session, that whoever sends it on Telegram is this client. */
@Entity
@Getter @NoArgsConstructor(access = AccessLevel.PROTECTED) @AllArgsConstructor
public class TelegramLinkCode {
    @Id
    private String code;
    @Column(nullable = false)
    private String customerId;
    private String customerName;
    @Column(nullable = false)
    private Instant expiresAt;
}
