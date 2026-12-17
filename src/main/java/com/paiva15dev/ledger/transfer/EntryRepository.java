package com.paiva15dev.ledger.transfer;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntryRepository extends JpaRepository<Entry, Long> {

    List<Entry> findByTransactionId(UUID transactionId);

    long countByAccountId(UUID accountId);
}
