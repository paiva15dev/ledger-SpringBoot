package com.paiva15dev.ledger.statement;

import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.shared.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatementService {

    private final AccountRepository accounts;
    private final StatementRepository statements;

    public StatementService(AccountRepository accounts, StatementRepository statements) {
        this.accounts = accounts;
        this.statements = statements;
    }

    @Transactional(readOnly = true)
    public StatementPage statement(UUID accountId, Long before, int limit) {
        if (!accounts.existsById(accountId)) {
            throw new ResourceNotFoundException("Conta não encontrada: " + accountId);
        }

        // Sem cursor = primeira página: "id menor que o maior long" pega tudo.
        long cursor = before == null ? Long.MAX_VALUE : before;

        // Busca UMA linha a mais do que o pedido só para saber se existe próxima página,
        // sem precisar de um COUNT(*) separado.
        List<StatementEntry> rows = statements.findPage(accountId, cursor, PageRequest.ofSize(limit + 1));

        boolean hasMore = rows.size() > limit;
        List<StatementEntry> items = hasMore ? rows.subList(0, limit) : rows;
        Long nextCursor = hasMore ? items.get(items.size() - 1).id() : null;
        return new StatementPage(List.copyOf(items), nextCursor);
    }
}
