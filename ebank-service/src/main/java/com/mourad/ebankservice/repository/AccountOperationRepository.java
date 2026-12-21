package com.mourad.ebankservice.repository;

import com.mourad.ebankservice.entity.AccountOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface AccountOperationRepository extends JpaRepository<AccountOperation, Long> {
    List<AccountOperation> findByAccountIdOrderByIdDesc(String accountId);

    List<AccountOperation> findTop100ByPublishedFalseOrderById();

    @Modifying
    @Transactional
    @Query("update AccountOperation o set o.published = true where o.id = :id")
    void markPublished(Long id);
}
