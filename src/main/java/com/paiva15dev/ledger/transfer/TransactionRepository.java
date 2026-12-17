package com.paiva15dev.ledger.transfer;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * Reserva a chave de idempotência de forma atômica.
     * Retorna 1 se esta requisição foi a primeira a usar a chave, 0 se a chave já existia.
     *
     * Se outra transação estiver inserindo a mesma chave neste instante (ainda sem commit),
     * o PostgreSQL ESPERA ela terminar antes de decidir: assim, duas requisições simultâneas
     * com a mesma chave nunca executam a transferência duas vezes.
     */
    @Modifying
    @Query(value = """
            insert into transactions (id, idempotency_key, request_hash)
            values (:id, :idempotencyKey, :requestHash)
            on conflict (idempotency_key) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("idempotencyKey") String idempotencyKey,
                       @Param("requestHash") String requestHash);
}
