package com.paiva15dev.ledger.transfer;

import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.shared.BusinessRuleException;
import com.paiva15dev.ledger.shared.ResourceNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final EntryRepository entries;

    public TransferService(AccountRepository accounts,
                           TransactionRepository transactions,
                           EntryRepository entries) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
    }

    /**
     * Tudo abaixo roda em UMA transação: ou as duas contas são atualizadas e as duas
     * entries gravadas, ou nada acontece (qualquer RuntimeException faz rollback).
     */
    @Transactional
    public Transaction transfer(UUID fromId, UUID toId, long amount) {
        if (fromId.equals(toId)) {
            throw new BusinessRuleException("Origem e destino devem ser contas diferentes");
        }

        // 1. Trava as duas contas, em ordem fixa de id.
        Map<UUID, Account> locked = accounts.findAllByIdForUpdate(List.of(fromId, toId)).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        Account from = locked.get(fromId);
        Account to = locked.get(toId);
        if (from == null) {
            throw new ResourceNotFoundException("Conta de origem não encontrada: " + fromId);
        }
        if (to == null) {
            throw new ResourceNotFoundException("Conta de destino não encontrada: " + toId);
        }

        // 2. Aplica a regra de saldo (lança InsufficientFundsException se faltar dinheiro).
        from.apply(-amount);
        to.apply(amount);

        // 3. Registra a operação e as duas entries (débito e crédito).
        // Por enquanto a chave de idempotência é aleatória; no passo 5 ela vem do header.
        Transaction transaction = transactions.saveAndFlush(
                new Transaction(UUID.randomUUID().toString(), hash(fromId, toId, amount)));
        entries.saveAll(List.of(
                new Entry(transaction.getId(), fromId, -amount),
                new Entry(transaction.getId(), toId, amount)));

        // 4. No commit, o Hibernate detecta que from e to mudaram e emite os UPDATEs.
        return transaction;
    }

    private static String hash(UUID from, UUID to, long amount) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((from + "|" + to + "|" + amount).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
