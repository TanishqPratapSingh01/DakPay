package com.demo.upimesh;

import com.demo.upimesh.model.PaymentInstruction;
import com.demo.upimesh.service.HybridCryptoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HybridCryptoServiceTest {

    private final HybridCryptoService crypto = new HybridCryptoService(new ObjectMapper());

    private PaymentInstruction sample() {
        return new PaymentInstruction("pratap@demo", "singh@demo",
                new BigDecimal("500.00"), "1234",
                UUID.randomUUID().toString(), System.currentTimeMillis());
    }

    @Test
    void encryptThenDecryptReturnsOriginal() throws Exception {
        PaymentInstruction original = sample();
        HybridCryptoService.EncryptedPacket encrypted = crypto.encrypt(original);
        PaymentInstruction decrypted = crypto.decrypt(encrypted);
        assertEquals(original, decrypted);   // records compare field by field
    }

    @Test
    void tamperedCiphertextIsRejected() throws Exception {
        HybridCryptoService.EncryptedPacket encrypted = crypto.encrypt(sample());

        byte[] bytes = Base64.getDecoder().decode(encrypted.ciphertext());
        bytes[0] ^= 0xFF;   // flip a bit — GCM auth tag must catch this
        HybridCryptoService.EncryptedPacket tampered = new HybridCryptoService.EncryptedPacket(
                encrypted.encryptedKey(), encrypted.iv(),
                Base64.getEncoder().encodeToString(bytes));

        assertThrows(Exception.class, () -> crypto.decrypt(tampered));
    }

    @Test
    void sha256IsStableAndHex() {
        String a = crypto.sha256Hex("dakpay");
        assertEquals(a, crypto.sha256Hex("dakpay"));
        assertEquals(64, a.length());
    }
}
