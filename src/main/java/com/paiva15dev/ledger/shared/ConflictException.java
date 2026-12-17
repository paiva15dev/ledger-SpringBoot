package com.paiva15dev.ledger.shared;

/** A requisição conflita com o estado atual do sistema (vira HTTP 409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
