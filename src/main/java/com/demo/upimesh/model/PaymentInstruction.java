package com.demo.upimesh.model;

import java.math.BigDecimal;

// The secret payload. This JSON is what actually gets encrypted.
// timestamp + nonce protect against replay attacks.
public record PaymentInstruction(
        String senderVpa,
        String receiverVpa,
        BigDecimal amount,
        String pin,
        String nonce,        // unique per payment → each payment is distinct
        long timestamp)      // creation time → backend rejects stale packets
{}
