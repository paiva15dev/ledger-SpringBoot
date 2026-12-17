package com.paiva15dev.ledger.account;

import java.util.UUID;

/** Saldo em centavos: 1050 = R$ 10,50. */
public record AccountResponse(UUID id, String owner, long balance) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getOwner(), account.getBalance());
    }
}
