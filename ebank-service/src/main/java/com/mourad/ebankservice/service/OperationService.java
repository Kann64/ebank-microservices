package com.mourad.ebankservice.service;

import com.mourad.ebankservice.dto.OperationRequest;
import com.mourad.ebankservice.dto.OperationView;
import com.mourad.ebankservice.entity.AccountOperation;
import com.mourad.ebankservice.entity.BankAccount;
import com.mourad.ebankservice.entity.OperationType;
import com.mourad.ebankservice.exception.AccountNotFoundException;
import com.mourad.ebankservice.exception.InsufficientBalanceException;
import com.mourad.ebankservice.repository.AccountOperationRepository;
import com.mourad.ebankservice.repository.BankAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OperationService {
    private final BankAccountRepository accountRepository;
    private final AccountOperationRepository operationRepository;

    public OperationService(BankAccountRepository accountRepository, AccountOperationRepository operationRepository) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
    }

    /** Changes the balance and records the operation together. OperationPublisher then sends it to Kafka. */
    @Transactional
    public OperationView record(String accountId, OperationRequest request) {
        BankAccount account = accountRepository.findForUpdate(accountId).orElseThrow(AccountNotFoundException::new);

        BigDecimal balance = request.type() == OperationType.CREDIT
                ? account.getBalance().add(request.amount())
                : account.getBalance().subtract(request.amount());
        if (request.type() == OperationType.DEBIT && balance.signum() < 0) {
            throw new InsufficientBalanceException();
        }
        account.setBalance(balance);

        return OperationView.of(operationRepository.save(AccountOperation.builder()
                .eventId(UUID.randomUUID().toString())
                .accountId(accountId)
                .type(request.type())
                .amount(request.amount())
                .description(request.description())
                .date(Instant.now())
                .build()));
    }

    /** Latest first. */
    @Transactional(readOnly = true)
    public List<OperationView> findByAccount(String accountId) {
        if (!accountRepository.existsById(accountId)) {
            throw new AccountNotFoundException();
        }
        return operationRepository.findByAccountIdOrderByIdDesc(accountId).stream().map(OperationView::of).toList();
    }
}
