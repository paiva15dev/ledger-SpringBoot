package com.paiva15dev.ledger.statement;

import java.time.Instant;
import java.util.UUID;

/** Uma linha do extrato. amount em centavos: negativo = saída, positivo = entrada. */
public record StatementEntry(Long id, UUID transactionId, long amount, Instant createdAt) {
}
