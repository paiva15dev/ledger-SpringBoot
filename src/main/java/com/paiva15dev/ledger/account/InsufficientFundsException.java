package com.paiva15dev.ledger.account;

import com.paiva15dev.ledger.shared.BusinessRuleException;
import java.util.UUID;

public class InsufficientFundsException extends BusinessRuleException {

    public InsufficientFundsException(UUID accountId) {
        super("Saldo insuficiente na conta " + accountId);
    }
}
