package com.paiva15dev.ledger.shared;

/** Requisição bem formada, mas que viola uma regra de negócio (vira HTTP 422). */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
