package com.mourad.creditservice.exception;

public class AlreadyDecidedException extends RuntimeException {
    public AlreadyDecidedException(String reference) {
        super("Credit request " + reference + " has already been decided");
    }
}
