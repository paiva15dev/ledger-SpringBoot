package com.paiva15dev.ledger.transfer;

import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.shared.BusinessRuleException;
import com.paiva15dev.ledger.shared.ConflictException;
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
     * Tudo abaixo roda em UMA transação: ou a chave é reservada, as contas atualizadas e as
     * entries gravadas, ou nada acontece. Se a transferência falhar (saldo insuficiente, conta
     * inexistente...), o rollback desfaz também a reserva da chave, e o cliente pode tentar
     * de novo com a mesma chave.
     */
    @Transactional
    public TransferResult transfer(String idempotencyKey, UUID fromId, UUID toId, long amount) {
        if (fromId.equals(toId)) {
            throw new BusinessRuleException("Origem e destino devem ser contas diferentes");
        }

        // 1. Reserva a chave. inserted == 0 significa que ela já existia.
        String requestHash = hash(fromId, toId, amount);
        int inserted = transactions.insertIfAbsent(UUID.randomUUID(), idempotencyKey, requestHash);
        Transaction transaction = transactions.findByIdempotencyKey(idempotencyKey).orElseThrow();

        if (inserted == 0) {
            // 2a. Chave repetida: se o corpo for o mesmo, devolve o resultado original.
            if (!transaction.getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "Idempotency-Key já foi usada em uma requisição diferente");
            }
            return new TransferResult(transaction, true);
        }

        // 2b. Chave nova: trava as duas contas, sempre em ordem fixa de id.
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

        // 3. Aplica a regra de saldo (lança InsufficientFundsException se faltar dinheiro).
        from.apply(-amount);
        to.apply(amount);

        // 4. Grava o débito e o crédito. No commit, o Hibernate emite os UPDATEs dos saldos.
        entries.saveAll(List.of(
                new Entry(transaction.getId(), fromId, -amount),
                new Entry(transaction.getId(), toId, amount)));

        return new TransferResult(transaction, false);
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
