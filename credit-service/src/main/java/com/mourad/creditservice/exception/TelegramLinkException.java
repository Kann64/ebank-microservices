package com.mourad.creditservice.exception;

/** The link cannot be made. The message is meant for the client. */
public class TelegramLinkException extends RuntimeException {
    public TelegramLinkException(String message) {
        super(message);
    }
}
