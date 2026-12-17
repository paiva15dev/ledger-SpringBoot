package com.paiva15dev.ledger.statement;

import com.paiva15dev.ledger.transfer.Entry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Estende Repository (e não JpaRepository) porque o extrato só lê:
 * não precisa expor save, delete etc.
 */
public interface StatementRepository extends Repository<Entry, Long> {

    /**
     * "Me dê as entries desta conta com id menor que o cursor, da mais nova para a mais antiga."
     * O índice (account_id, id) da V1 atende exatamente este filtro e esta ordem,
     * então o custo não cresce com o número da página.
     */
    @Query("""
            select new com.paiva15dev.ledger.statement.StatementEntry(
                e.id, e.transactionId, e.amount, t.createdAt)
            from Entry e
            join Transaction t on t.id = e.transactionId
            where e.accountId = :accountId
              and e.id < :before
            order by e.id desc
            """)
    List<StatementEntry> findPage(@Param("accountId") UUID accountId,
                                  @Param("before") long before,
                                  Pageable pageable);
}
