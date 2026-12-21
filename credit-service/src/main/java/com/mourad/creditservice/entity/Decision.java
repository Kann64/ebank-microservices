package com.mourad.creditservice.entity;

/** What an adviser can answer. Separate from CreditStatus so PENDING is never a valid decision. */
public enum Decision {
    ACCEPTED, REFUSED;

    CreditStatus status() {
        return this == ACCEPTED ? CreditStatus.ACCEPTED : CreditStatus.REFUSED;
    }
}
