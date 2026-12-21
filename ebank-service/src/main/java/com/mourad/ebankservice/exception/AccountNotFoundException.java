package com.mourad.ebankservice.exception;

public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException() {
        super("Bank account not found");
    }
}
