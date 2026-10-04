package com.demo.upimesh.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payment_transactions")   // "transactions" IS reserved — avoid it
public class PaymentTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String transactionId;     // UUID shown in the ledger

    private String senderVpa;
    private String receiverVpa;
    private BigDecimal amount;
    private String status;            // SETTLED
    private String bridgeNodeId;      // which bridge uploaded it
    private int hopCount;             // how many mesh hops it took
    private Instant settledAt;        // when it settled

    public PaymentTransaction() {}

    public PaymentTransaction(String transactionId, String senderVpa, String receiverVpa,
                              BigDecimal amount, String status, String bridgeNodeId,
                              int hopCount, Instant settledAt) {
        this.transactionId = transactionId;
        this.senderVpa = senderVpa;
        this.receiverVpa = receiverVpa;
        this.amount = amount;
        this.status = status;
        this.bridgeNodeId = bridgeNodeId;
        this.hopCount = hopCount;
        this.settledAt = settledAt;
    }

    public Long getId()               { return id; }
    public String getTransactionId()  { return transactionId; }
    public String getSenderVpa()      { return senderVpa; }
    public String getReceiverVpa()    { return receiverVpa; }
    public BigDecimal getAmount()     { return amount; }
    public String getStatus()         { return status; }
    public String getBridgeNodeId()   { return bridgeNodeId; }
    public int getHopCount()          { return hopCount; }
    public Instant getSettledAt()     { return settledAt; }
}
