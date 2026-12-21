package com.mourad.creditservice.repository;

import com.mourad.creditservice.entity.TelegramLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, Long> {
    Optional<TelegramLink> findByCustomerId(String customerId);
}
