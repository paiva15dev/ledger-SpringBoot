package com.paiva15dev.ledger.account;

import com.paiva15dev.ledger.shared.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    public Account create(String owner) {
        // Contas criadas pela API nunca podem ficar negativas.
        // Só a conta "externa" (migration V2) tem allow_negative = true.
        return accounts.save(new Account(owner, false));
    }

    @Transactional(readOnly = true)
    public Account get(UUID id) {
        return accounts.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Conta não encontrada: " + id));
    }
}
