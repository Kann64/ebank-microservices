package com.mourad.ebankservice.controller;

import com.mourad.ebankservice.dto.OperationRequest;
import com.mourad.ebankservice.dto.OperationView;
import com.mourad.ebankservice.entity.BankAccount;
import com.mourad.ebankservice.service.EbankService;
import com.mourad.ebankservice.service.OperationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class EbankRestController {
    private EbankService ebankService;
    private OperationService operationService;

    public EbankRestController(EbankService ebankService, OperationService operationService) {
        this.ebankService = ebankService;
        this.operationService = operationService;
    }
    @GetMapping("/accounts")
    public List<BankAccount> getAllBankAccounts(){
        return ebankService.getAllBankAccounts();
    }
    @GetMapping("/accounts/{id}")
    public BankAccount getBankAccountById(@PathVariable String id) {
        return ebankService.getBankAccountById(id);
    }
    @PostMapping("/accounts")
    public BankAccount saveAccount(@RequestBody BankAccount bankAccount){
        return ebankService.save(bankAccount);
    }
    @GetMapping("/accounts/{id}/operations")
    public List<OperationView> getOperations(@PathVariable String id) {
        return operationService.findByAccount(id);
    }
    @PostMapping("/accounts/{id}/operations")
    @ResponseStatus(HttpStatus.CREATED)
    public OperationView recordOperation(@PathVariable String id, @Valid @RequestBody OperationRequest request) {
        return operationService.record(id, request);
    }
}
