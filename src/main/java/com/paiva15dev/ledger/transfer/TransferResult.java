package com.paiva15dev.ledger.transfer;

/** replayed = true quando a chave de idempotência já tinha sido usada e nada foi reexecutado. */
public record TransferResult(Transaction transaction, boolean replayed) {
}
