package com.demo.upimesh;

import com.demo.upimesh.model.AccountRepository;
import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.model.Transaction;
import com.demo.upimesh.model.TransactionRepository;
import com.demo.upimesh.service.BridgeIngestionService;
import com.demo.upimesh.service.BridgeIngestionService.IngestResult;
import com.demo.upimesh.service.DemoService;
import com.demo.upimesh.service.IdempotencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:dakpay_recovery")
class PaymentRecoveryTest {
    @Autowired DemoService demo;
    @Autowired BridgeIngestionService bridge;
    @Autowired AccountRepository accounts;
    @Autowired TransactionRepository transactions;
    @Autowired IdempotencyService cache;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void resetLedger() {
        cache.clear();
        transactions.deleteAll();
        accounts.deleteAll();
        demo.seedAccounts();
    }

    private MeshPacket payment(String recipient, String amount) throws Exception {
        return demo.createPacket("alice@demo", recipient, new BigDecimal(amount), "1234", 5);
    }

    private BigDecimal balance(String vpa) {
        return accounts.findById(vpa).orElseThrow().getBalance();
    }

    private List<IngestResult> race(MeshPacket first, MeshPacket second) throws Exception {
        var start = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return bridge.ingest(first, "east", 1);
            });
            var b = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return bridge.ingest(second, "west", 2);
            });
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void concurrentPaymentsCannotSpendTheSameBalanceTwice() throws Exception {
        var results = race(payment("bob@demo", "4000.00"), payment("carol@demo", "4000.00"));
        assertThat(results).extracting(IngestResult::outcome)
                .containsExactlyInAnyOrder("SETTLED", "REJECTED");
        assertThat(transactions.findAll()).extracting(Transaction::getStatus)
                .containsExactlyInAnyOrder(Transaction.Status.SETTLED, Transaction.Status.REJECTED);
        assertThat(balance("alice@demo")).isEqualByComparingTo("1000.00");
        assertThat(balance("bob@demo").add(balance("carol@demo"))).isEqualByComparingTo("7500.00");
    }

    @Test
    void equalAmountsInDistinctPacketsBothSettle() throws Exception {
        var results = race(payment("bob@demo", "125.50"), payment("bob@demo", "125.50"));
        assertThat(results).extracting(IngestResult::outcome).containsExactly("SETTLED", "SETTLED");
        assertThat(results).extracting(IngestResult::transactionId).doesNotHaveDuplicates();
        assertThat(transactions.count()).isEqualTo(2);
        assertThat(balance("alice@demo")).isEqualByComparingTo("4749.00");
        assertThat(balance("bob@demo")).isEqualByComparingTo("1251.00");
    }

    @Test
    void oppositeDirectionsUseTheSameLockOrder() throws Exception {
        MeshPacket reverse = demo.createPacket("bob@demo", "alice@demo", new BigDecimal("75.00"), "1234", 5);
        var results = race(payment("bob@demo", "200.00"), reverse);
        assertThat(results).extracting(IngestResult::outcome).containsExactly("SETTLED", "SETTLED");
        assertThat(transactions.count()).isEqualTo(2);
        assertThat(balance("alice@demo")).isEqualByComparingTo("4875.00");
        assertThat(balance("bob@demo")).isEqualByComparingTo("1125.00");
    }

    @Test
    void failedLedgerWriteRollsBackAndAllowsOneRetry() throws Exception {
        MeshPacket packet = payment("bob@demo", "325.25");
        // Fail the actual ledger insert after both balances have been changed in the transaction.
        jdbc.execute("ALTER TABLE transactions ADD CONSTRAINT fail_write CHECK (amount <> 325.25)");
        try {
            assertThat(bridge.ingest(packet, "east", 1).outcome()).isEqualTo("INVALID");
            assertThat(transactions.count()).isZero();
            assertThat(balance("alice@demo")).isEqualByComparingTo("5000.00");
            assertThat(balance("bob@demo")).isEqualByComparingTo("1000.00");
        } finally {
            jdbc.execute("ALTER TABLE transactions DROP CONSTRAINT fail_write");
        }

        assertThat(race(packet, packet)).extracting(IngestResult::outcome)
                .containsExactlyInAnyOrder("SETTLED", "DUPLICATE_DROPPED");
        assertThat(transactions.count()).isOne();
        assertThat(balance("alice@demo")).isEqualByComparingTo("4674.75");
        assertThat(balance("bob@demo")).isEqualByComparingTo("1325.25");
    }

    @Test
    void committedPaymentSurvivesLossOfTheDuplicateCache() throws Exception {
        MeshPacket packet = payment("bob@demo", "200.00");
        IngestResult first = bridge.ingest(packet, "east", 1);
        assertThat(first.outcome()).isEqualTo("SETTLED");
        cache.clear();
        assertThat(bridge.ingest(packet, "west", 2).outcome()).isEqualTo("DUPLICATE_DROPPED");
        assertThat(transactions.findAll()).extracting(Transaction::getId).containsExactly(first.transactionId());
        assertThat(balance("alice@demo")).isEqualByComparingTo("4800.00");
        assertThat(balance("bob@demo")).isEqualByComparingTo("1200.00");
    }
}
