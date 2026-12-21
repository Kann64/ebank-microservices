package com.mourad.creditservice.repository;

import com.mourad.creditservice.entity.TelegramLinkCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

public interface TelegramLinkCodeRepository extends JpaRepository<TelegramLinkCode, String> {

    /** Returns 1 for the caller that really used the code, 0 for anyone arriving second. */
    @Modifying
    @Query("delete from TelegramLinkCode c where c.code = :code")
    int consume(String code);

    @Modifying
    @Query("delete from TelegramLinkCode c where c.customerId = :customerId or c.expiresAt < :now")
    void deleteOldCodes(String customerId, Instant now);
}
