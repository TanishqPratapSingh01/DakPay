package com.demo.upimesh.service;

import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.model.PaymentInstruction;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * The backend pipeline. Every uploaded packet goes through, in order:
 *
 *   [1] SHA-256 hash  → claim it (only first delivery continues)
 *   [2] decrypt       → tampered packets fail here
 *   [3] freshness     → too old / from the future = reject
 *   [4] nonce         → same instruction replayed = reject
 *   [5] settle        → debit + credit + ledger (exactly once)
 */
@Service
public class BridgeIngestionService {

    // Outcome of the pipeline — this is what the API returns
    public record IngestResult(String status, String message,
                               String transactionId, int hopCount, String bridgeNodeId) {}

    private static final long FRESHNESS_WINDOW_MS = 10 * 60 * 1000; // ±10 minutes
    private static final long MAX_FUTURE_SKEW_MS = 30 * 1000;        // 30 s clock skew

    private final HybridCryptoService crypto;
    private final IdempotencyService idempotency;
    private final SettlementService settlement;
    private final ActivityLog activity;

    public BridgeIngestionService(HybridCryptoService crypto, IdempotencyService idempotency,
                                  SettlementService settlement, ActivityLog activity) {
        this.crypto = crypto;
        this.idempotency = idempotency;
        this.settlement = settlement;
        this.activity = activity;
    }

    public IngestResult ingest(MeshPacket packet, String bridgeNodeId) {
        int hops = packet.getHops();
        String packetHash = crypto.sha256Hex(packet.getCiphertext());

        // [1] IDEMPOTENCY — three bridges deliver the same packet:
        //     only the first putIfAbsent() succeeds, the other two stop here.
        if (!idempotency.claimPacket(packetHash)) {
            activity.add("DUPLICATE_DROPPED for packet " + packet.getPacketId().substring(0, 8));
            return new IngestResult("DUPLICATE_DROPPED",
                    "Packet hash already seen — not charged again", null, hops, bridgeNodeId);
        }

        // [2] DECRYPT — GCM's auth tag makes any tampering throw an exception
        PaymentInstruction instruction;
        try {
            instruction = crypto.decrypt(new HybridCryptoService.EncryptedPacket(
                    packet.getEncryptedKey(), packet.getIv(), packet.getCiphertext()));
        } catch (Exception e) {
            idempotency.releasePacket(packetHash);   // allow a clean retry later
            activity.add("INVALID packet " + packet.getPacketId().substring(0, 8)
                    + " — decryption failed (tampered?)");
            return new IngestResult("INVALID", "Decryption failed — packet was tampered with",
                    null, hops, bridgeNodeId);
        }

        // [3] FRESHNESS — timestamp lives INSIDE the encrypted payload
        long now = System.currentTimeMillis();
        if (instruction.timestamp() > now + MAX_FUTURE_SKEW_MS
                || now - instruction.timestamp() > FRESHNESS_WINDOW_MS) {
            idempotency.releasePacket(packetHash);
            activity.add("INVALID packet — timestamp outside freshness window");
            return new IngestResult("INVALID", "Timestamp outside the freshness window",
                    null, hops, bridgeNodeId);
        }

        // [4] REPLAY — same nonce = same payment instruction, already processed
        if (!idempotency.claimNonce(instruction.nonce())) {
            idempotency.releasePacket(packetHash);
            activity.add("REPLAY_REJECTED — nonce already used");
            return new IngestResult("REPLAY_REJECTED", "Nonce already used — replay detected",
                    null, hops, bridgeNodeId);
        }

        // [5] SETTLE — debit + credit + ledger in one DB transaction
        try {
            String transactionId = UUID.randomUUID().toString();
            settlement.settle(instruction.senderVpa(), instruction.receiverVpa(),
                    instruction.amount(), transactionId, bridgeNodeId, hops);
            activity.add("SETTLED " + transactionId.substring(0, 8) + ": "
                    + instruction.senderVpa() + " → " + instruction.receiverVpa()
                    + " ₹" + instruction.amount());
            return new IngestResult("SETTLED", "Payment settled",
                    transactionId, hops, bridgeNodeId);
        } catch (Exception e) {
            // settlement failed → release both claims so a corrected packet could retry
            idempotency.releaseNonce(instruction.nonce());
            idempotency.releasePacket(packetHash);
            activity.add("INVALID packet — settlement failed: " + e.getMessage());
            return new IngestResult("INVALID", e.getMessage(), null, hops, bridgeNodeId);
        }
    }
}
