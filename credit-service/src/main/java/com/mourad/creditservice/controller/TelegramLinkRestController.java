package com.mourad.creditservice.controller;

import com.mourad.creditservice.entity.TelegramLink;
import com.mourad.creditservice.entity.TelegramLinkCode;
import com.mourad.creditservice.service.TelegramLinkService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

/** The Angular half of the linking: always about the logged-in client. */
@RestController
@RequestMapping("/telegram-link")
@PreAuthorize("hasRole('CLIENT')")
@SecurityRequirement(name = "bearer")
public class TelegramLinkRestController {
    private final TelegramLinkService telegramLinks;

    public TelegramLinkRestController(TelegramLinkService telegramLinks) {
        this.telegramLinks = telegramLinks;
    }

    /** linkedAt is null when no Telegram account is linked. */
    public record LinkState(Instant linkedAt) {
    }

    public record LinkCode(String code, Instant expiresAt) {
    }

    @GetMapping
    public LinkState state(@AuthenticationPrincipal Jwt jwt) {
        return new LinkState(telegramLinks.findByCustomer(jwt.getSubject())
                .map(TelegramLink::getLinkedAt).orElse(null));
    }

    @PostMapping("/code")
    @ResponseStatus(HttpStatus.CREATED)
    public LinkCode createCode(@AuthenticationPrincipal Jwt jwt) {
        TelegramLinkCode code = telegramLinks.createCode(jwt.getSubject(), jwt.getClaimAsString("preferred_username"));
        return new LinkCode(code.getCode(), code.getExpiresAt());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt) {
        telegramLinks.unlink(jwt.getSubject());
    }
}
