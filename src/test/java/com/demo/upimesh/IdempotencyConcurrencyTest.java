package com.demo.upimesh;

import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.model.PaymentInstruction;
import com.demo.upimesh.repo.AccountRepository;
import com.demo.upimesh.service.BridgeIngestionService;
import com.demo.upimesh.service.HybridCryptoService;
import com.demo.upimesh.service.IdempotencyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The core guarantee: 3 bridges deliver the SAME packet at the SAME time.
 * Expected: 1 × SETTLED + 2 × DUPLICATE_DROPPED, sender debited exactly once.
 */
@SpringBootTest
class IdempotencyConcurrencyTest {

    @Autowired HybridCryptoService crypto;
    @Autowired BridgeIngestionService ingestion;
    @Autowired IdempotencyService idempotency;
    @Autowired AccountRepository accounts;

    @Test
    void samePacketDeliveredThriceSettlesOnce() throws Exception {
        idempotency.reset();

        PaymentInstruction instruction = new PaymentInstruction(
                "pratap@demo", "singh@demo", new BigDecimal("500.00"), "1234",
                UUID.randomUUID().toString(), System.currentTimeMillis());
        HybridCryptoService.EncryptedPacket encrypted = crypto.encrypt(instruction);
        MeshPacket packet = new MeshPacket(UUID.randomUUID().toString(),
                encrypted.encryptedKey(), encrypted.iv(), encrypted.ciphertext(),
                System.currentTimeMillis(), 5, 3);

        BigDecimal senderBefore = accounts.findByVpa("pratap@demo").orElseThrow().getBalance();
        BigDecimal receiverBefore = accounts.findByVpa("singh@demo").orElseThrow().getBalance();

        // three bridge nodes upload simultaneously
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch startLine = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            String bridgeId = "bridge-" + i;
            futures.add(pool.submit(() -> {
                startLine.await();
                return ingestion.ingest(packet, bridgeId).status();
            }));
        }
        startLine.countDown();

        List<String> statuses = new ArrayList<>();
        for (Future<String> future : futures) {
            statuses.add(future.get(10, TimeUnit.SECONDS));
        }
        pool.shutdown();

        long settled = statuses.stream().filter("SETTLED"::equals).count();
        long duplicates = statuses.stream().filter("DUPLICATE_DROPPED"::equals).count();
        assertEquals(1, settled, "exactly one settlement expected: " + statuses);
        assertEquals(2, duplicates, "other two must be dropped: " + statuses);

        // money moved exactly once (compareTo ignores scale differences)
        BigDecimal senderAfter = accounts.findByVpa("pratap@demo").orElseThrow().getBalance();
        BigDecimal receiverAfter = accounts.findByVpa("singh@demo").orElseThrow().getBalance();
        assertEquals(0, senderBefore.subtract(new BigDecimal("500.00")).compareTo(senderAfter));
        assertEquals(0, receiverBefore.add(new BigDecimal("500.00")).compareTo(receiverAfter));
    }
}
