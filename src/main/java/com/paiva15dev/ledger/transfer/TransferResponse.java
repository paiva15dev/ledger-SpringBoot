package com.paiva15dev.ledger.transfer;

import java.time.Instant;
import java.util.UUID;

public record TransferResponse(
        UUID transactionId,
        UUID fromAccountId,
        UUID toAccountId,
        long amount,
        Instant createdAt) {
}
