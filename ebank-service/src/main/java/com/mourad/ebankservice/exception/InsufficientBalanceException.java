package com.mourad.ebankservice.exception;

public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException() {
        super("The balance of this account is too low for this debit");
    }
}
