package com.paiva15dev.ledger.transfer;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/** amount em centavos, sempre positivo: o sentido (débito/crédito) vem de origem e destino. */
public record TransferRequest(
        @NotNull UUID fromAccountId,
        @NotNull UUID toAccountId,
        @Positive long amount) {
}
