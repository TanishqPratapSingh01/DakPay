package com.demo.upimesh.service;

import com.demo.upimesh.model.Account;
import com.demo.upimesh.model.PaymentTransaction;
import com.demo.upimesh.repo.AccountRepository;
import com.demo.upimesh.repo.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Moves the money. All three database writes happen in ONE transaction:
 *
 *      debit sender  ─┐
 *      credit receiver├─ all or nothing
 *      write ledger   ─┘
 *
 * If anything fails, Spring rolls everything back — no partial payments.
 */
@Service
public class SettlementService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public SettlementService(AccountRepository accounts, TransactionRepository transactions) {
        this.accounts = accounts;
        this.transactions = transactions;
    }

    @Transactional
    public PaymentTransaction settle(String senderVpa, String receiverVpa, BigDecimal amount,
                                     String transactionId, String bridgeNodeId, int hopCount) {

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        Account sender = accounts.findByVpa(senderVpa)
                .orElseThrow(() -> new IllegalArgumentException("Unknown sender: " + senderVpa));
        Account receiver = accounts.findByVpa(receiverVpa)
                .orElseThrow(() -> new IllegalArgumentException("Unknown receiver: " + receiverVpa));

        if (sender.getBalance().compareTo(amount) < 0) {
            throw new IllegalStateException(
                    "Insufficient funds: has " + sender.getBalance() + ", needs " + amount);
        }

        // debit + credit  (@Version on Account blocks conflicting concurrent updates)
        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));
        accounts.save(sender);
        accounts.save(receiver);

        // ledger entry
        PaymentTransaction tx = new PaymentTransaction(transactionId, senderVpa, receiverVpa,
                amount, "SETTLED", bridgeNodeId, hopCount, Instant.now());
        return transactions.save(tx);
    }
}
