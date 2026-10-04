package com.demo.upimesh.service;

import com.demo.upimesh.model.Account;
import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.model.PaymentInstruction;
import com.demo.upimesh.repo.AccountRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Demo setup: seeds the two accounts and creates (encrypts) payments.
 * Identities: pratap@demo and singh@demo, sender device phone-pratap.
 */
@Service
public class DemoService {

    private final AccountRepository accounts;
    private final HybridCryptoService crypto;
    private final MeshSimulatorService mesh;
    private final ActivityLog activity;

    public DemoService(AccountRepository accounts, HybridCryptoService crypto,
                       MeshSimulatorService mesh, ActivityLog activity) {
        this.accounts = accounts;
        this.crypto = crypto;
        this.mesh = mesh;
        this.activity = activity;
    }

    @PostConstruct   // runs once when the app starts
    public void seed() {
        if (accounts.count() > 0) {
            return;   // already seeded
        }
        accounts.save(new Account("pratap@demo", "Pratap", new BigDecimal("5000.00")));
        accounts.save(new Account("singh@demo", "Singh", new BigDecimal("2500.00")));
        activity.add("Seeded demo accounts: pratap@demo (₹5000), singh@demo (₹2500)");
    }

    // Build + encrypt + drop the payment into the mesh at phone-pratap
    public MeshPacket createPayment(String senderVpa, String receiverVpa,
                                    BigDecimal amount, String pin) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be a positive number");
        }
        if (!"1234".equals(pin)) {
            throw new IllegalArgumentException("Invalid demo PIN (use 1234)");
        }
        if (senderVpa.equals(receiverVpa)) {
            throw new IllegalArgumentException("Sender and receiver must be different");
        }
        if (accounts.findByVpa(senderVpa).isEmpty()) {
            throw new IllegalArgumentException("Unknown sender: " + senderVpa);
        }
        if (accounts.findByVpa(receiverVpa).isEmpty()) {
            throw new IllegalArgumentException("Unknown receiver: " + receiverVpa);
        }

        PaymentInstruction instruction = new PaymentInstruction(
                senderVpa, receiverVpa, amount, pin,
                UUID.randomUUID().toString(),      // unique nonce per payment
                System.currentTimeMillis());       // freshness timestamp

        try {
            HybridCryptoService.EncryptedPacket encrypted = crypto.encrypt(instruction);
            MeshPacket packet = new MeshPacket(
                    UUID.randomUUID().toString(),
                    encrypted.encryptedKey(), encrypted.iv(), encrypted.ciphertext(),
                    System.currentTimeMillis(), 5);   // TTL 5 → expires after 5 hops
            mesh.inject(packet);
            activity.add("Payment created: " + senderVpa + " → " + receiverVpa
                    + " ₹" + amount + " (encrypted, nonce "
                    + instruction.nonce().substring(0, 8) + ")");
            return packet;
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed: " + e.getMessage(), e);
        }
    }
}
