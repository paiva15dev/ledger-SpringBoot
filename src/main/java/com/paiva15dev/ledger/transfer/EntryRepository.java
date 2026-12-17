package com.paiva15dev.ledger.transfer;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EntryRepository extends JpaRepository<Entry, Long> {

    List<Entry> findByTransactionId(UUID transactionId);

    long countByAccountId(UUID accountId);

    /** Soma de todos os lançamentos da conta: tem que ser igual ao saldo dela. */
    @Query("select coalesce(sum(e.amount), 0L) from Entry e where e.accountId = :accountId")
    long sumAmountByAccountId(@Param("accountId") UUID accountId);
}
