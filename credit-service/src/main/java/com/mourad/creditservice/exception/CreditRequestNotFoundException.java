package com.mourad.creditservice.exception;

public class CreditRequestNotFoundException extends RuntimeException {
    public CreditRequestNotFoundException(String reference) {
        super("Credit request " + reference + " not found");
    }
}
