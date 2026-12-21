package com.mourad.creditservice.service;

import com.mourad.creditservice.entity.TelegramLink;
import com.mourad.creditservice.entity.TelegramLinkCode;
import com.mourad.creditservice.exception.TelegramLinkException;
import com.mourad.creditservice.repository.TelegramLinkCodeRepository;
import com.mourad.creditservice.repository.TelegramLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

@Service
@Transactional
public class TelegramLinkService {
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);

    private final TelegramLinkRepository links;
    private final TelegramLinkCodeRepository codes;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinkService(TelegramLinkRepository links, TelegramLinkCodeRepository codes) {
        this.links = links;
        this.codes = codes;
    }

    /** Creates a single-use code and cancels the client's previous one. */
    public TelegramLinkCode createCode(String customerId, String customerName) {
        if (links.findByCustomerId(customerId).isPresent()) {
            throw new TelegramLinkException("A Telegram account is already linked. Unlink it first.");
        }
        Instant now = Instant.now();
        codes.deleteOldCodes(customerId, now);

        // 128 random bits: cannot be guessed, and fits the 64 characters of a Telegram start link
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return codes.save(new TelegramLinkCode(code, customerId, customerName, now.plus(CODE_LIFETIME)));
    }

    /**
     * Existing links are never replaced silently: otherwise, making someone open a link
     * would be enough to attach their Telegram account to another client.
     */
    public TelegramLink link(long telegramUserId, String code) {
        TelegramLinkCode linkCode = codes.findById(code)
                .filter(c -> c.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new TelegramLinkException(
                        "This code is unknown, already used or expired. Create a new one in your E-Bank space."));
        if (links.existsById(telegramUserId)) {
            throw new TelegramLinkException("This Telegram account is already linked to an E-Bank client. "
                    + "Unlink it from that client's E-Bank space first.");
        }
        if (links.findByCustomerId(linkCode.getCustomerId()).isPresent()) {
            throw new TelegramLinkException("This E-Bank client already has a linked Telegram account.");
        }
        if (codes.consume(code) == 0) {
            throw new TelegramLinkException("This code has already been used.");
        }
        return links.save(new TelegramLink(telegramUserId, linkCode.getCustomerId(),
                linkCode.getCustomerName(), Instant.now()));
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> findByTelegramUser(long telegramUserId) {
        return links.findById(telegramUserId);
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> findByCustomer(String customerId) {
        return links.findByCustomerId(customerId);
    }

    public void unlink(String customerId) {
        links.findByCustomerId(customerId).ifPresent(links::delete);
    }
}
