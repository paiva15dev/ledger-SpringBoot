package com.paiva15dev.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.account.InsufficientFundsException;
import com.paiva15dev.ledger.transfer.EntryRepository;
import com.paiva15dev.ledger.transfer.TransferService;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Chama o TransferService direto (sem HTTP) de várias threads ao mesmo tempo.
 * O que se prova não é "uma transferência funciona", e sim que, MESMO com muitas
 * disputando as mesmas contas, o livro-razão continua consistente.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TransferConcurrencyTest {

    private static final UUID EXTERNAL_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final int THREADS = 16;

    @Autowired
    TransferService transfers;

    @Autowired
    AccountRepository accounts;

    @Autowired
    EntryRepository entries;

    @Test
    void manyRandomTransfersKeepTheLedgerConsistent() throws Exception {
        int accountCount = 5;
        long initialBalance = 10_000;
        List<UUID> ids = createFundedAccounts(accountCount, initialBalance);

        // As operações são sorteadas com semente fixa: o roteiro é sempre o mesmo,
        // só o entrelaçamento das threads muda de uma execução para outra.
        Random random = new Random(42);
        List<Op> operations = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            int from = random.nextInt(accountCount);
            int to = random.nextInt(accountCount - 1);
            if (to >= from) {
                to++; // garante origem diferente do destino
            }
            operations.add(new Op(ids.get(from), ids.get(to), 1 + random.nextInt(3_000)));
        }

        Outcome outcome = run(operations);

        assertThat(outcome.unexpected()).as("exceções inesperadas (deadlock? lock timeout?)").isEmpty();
        assertThat(outcome.succeeded() + outcome.rejected()).isEqualTo(operations.size());
        assertThat(outcome.succeeded()).isPositive();
        assertConsistent(ids, accountCount * initialBalance);
    }

    @Test
    void transfersInOppositeDirectionsNeverDeadlock() throws Exception {
        List<UUID> ids = createFundedAccounts(2, 1_000);
        UUID a = ids.get(0);
        UUID b = ids.get(1);

        // A→B e B→A intercaladas: se cada uma travasse "origem e depois destino",
        // uma esperaria a outra para sempre. Com o lock em ordem de id, todas passam.
        List<Op> operations = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            operations.add(new Op(a, b, 1));
            operations.add(new Op(b, a, 1));
        }

        Outcome outcome = run(operations);

        assertThat(outcome.unexpected()).as("exceções inesperadas (deadlock?)").isEmpty();
        assertThat(outcome.succeeded()).isEqualTo(200);
        assertThat(outcome.rejected()).isZero();
        assertThat(accounts.findById(a).orElseThrow().getBalance()).isEqualTo(1_000);
        assertThat(accounts.findById(b).orElseThrow().getBalance()).isEqualTo(1_000);
        assertConsistent(ids, 2_000);
    }

    // ---------- verificações ----------

    /**
     * As invariantes de um livro-razão:
     * 1. nenhuma conta comum fica negativa;
     * 2. o saldo de cada conta é a soma dos seus lançamentos;
     * 3. o dinheiro só circulou entre as contas do teste (a soma delas não mudou);
     * 4. a soma de TODOS os saldos do banco é zero (a conta externa compensa os depósitos).
     */
    private void assertConsistent(List<UUID> ids, long expectedTotal) {
        long total = 0;
        for (UUID id : ids) {
            long balance = accounts.findById(id).orElseThrow().getBalance();
            assertThat(balance).as("saldo da conta %s", id).isGreaterThanOrEqualTo(0);
            assertThat(balance).as("saldo x soma das entries da conta %s", id)
                    .isEqualTo(entries.sumAmountByAccountId(id));
            total += balance;
        }
        assertThat(total).as("soma dos saldos das contas do teste").isEqualTo(expectedTotal);

        long globalSum = accounts.findAll().stream().mapToLong(Account::getBalance).sum();
        assertThat(globalSum).as("soma de todos os saldos do banco").isZero();
    }

    // ---------- execução concorrente ----------

    private Outcome run(List<Op> operations) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        Queue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        for (Op op : operations) {
            pool.submit(() -> {
                try {
                    start.await(); // todas as threads largam juntas
                    transfers.transfer(UUID.randomUUID().toString(), op.from(), op.to(), op.amount());
                    succeeded.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    rejected.incrementAndGet(); // esperado: saldo acabou
                } catch (Throwable t) {
                    unexpected.add(t);
                }
            });
        }
        start.countDown();
        pool.shutdown();

        boolean finished = pool.awaitTermination(60, TimeUnit.SECONDS);
        if (!finished) {
            pool.shutdownNow();
        }
        assertThat(finished).as("terminou no prazo (deadlock?)").isTrue();
        return new Outcome(succeeded.get(), rejected.get(), List.copyOf(unexpected));
    }

    private List<UUID> createFundedAccounts(int count, long initialBalance) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID id = accounts.save(new Account("Conta " + i, false)).getId();
            transfers.transfer(UUID.randomUUID().toString(), EXTERNAL_ID, id, initialBalance);
            ids.add(id);
        }
        return ids;
    }

    private record Op(UUID from, UUID to, long amount) {
    }

    private record Outcome(int succeeded, int rejected, List<Throwable> unexpected) {
    }
}
