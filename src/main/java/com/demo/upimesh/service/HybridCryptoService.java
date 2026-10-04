package com.demo.upimesh.service;

import com.demo.upimesh.model.PaymentInstruction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Hybrid encryption:
 *
 *   Payment JSON ──AES-256-GCM──▶ ciphertext        (fast, encrypts the data)
 *   AES key     ──RSA-OAEP─────▶ encryptedKey       (slow, protects the key)
 *
 * Server RSA public key encrypts, private key decrypts (only the backend can read).
 * GCM also authenticates: tampering with ciphertext makes decryption fail.
 */
@Service
public class HybridCryptoService {

    // The three pieces that make up an encrypted packet
    public record EncryptedPacket(String encryptedKey, String iv, String ciphertext) {}

    private final ObjectMapper mapper;
    private final java.security.PublicKey publicKey;
    private final java.security.PrivateKey privateKey;

    public HybridCryptoService(ObjectMapper mapper) {
        this.mapper = mapper;
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();
            this.publicKey = keyPair.getPublic();
            this.privateKey = keyPair.getPrivate();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA key generation failed", e);
        }
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    // Payment JSON -> { encryptedKey, iv, ciphertext }
    public EncryptedPacket encrypt(PaymentInstruction instruction) throws Exception {
        byte[] plaintext = mapper.writeValueAsBytes(instruction);

        // 1) random 256-bit AES key
        KeyGenerator keyGenerator = KeyGenerator.getInstance("AES");
        keyGenerator.init(256);
        SecretKey aesKey = keyGenerator.generateKey();

        // 2) random 12-byte IV (GCM standard)
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        // 3) AES-GCM encrypt the payload (128-bit auth tag appended automatically)
        Cipher gcm = Cipher.getInstance("AES/GCM/NoPadding");
        gcm.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
        byte[] ciphertext = gcm.doFinal(plaintext);

        // 4) RSA-OAEP encrypt the AES key with the server public key
        Cipher oaep = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        oaep.init(Cipher.ENCRYPT_MODE, publicKey, oaepParams());
        byte[] encryptedKey = oaep.doFinal(aesKey.getEncoded());

        return new EncryptedPacket(b64(encryptedKey), b64(iv), b64(ciphertext));
    }

    // Reverse of encrypt(). Throws if anything was tampered with.
    public PaymentInstruction decrypt(EncryptedPacket packet) throws Exception {
        byte[] encryptedKey = Base64.getDecoder().decode(packet.encryptedKey());
        byte[] iv = Base64.getDecoder().decode(packet.iv());
        byte[] ciphertext = Base64.getDecoder().decode(packet.ciphertext());

        // 1) RSA private key unwraps the AES key
        Cipher oaep = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        oaep.init(Cipher.DECRYPT_MODE, privateKey, oaepParams());
        byte[] keyBytes = oaep.doFinal(encryptedKey);

        // 2) AES-GCM decrypts + verifies the auth tag -> tampering throws here
        Cipher gcm = Cipher.getInstance("AES/GCM/NoPadding");
        gcm.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(128, iv));
        byte[] plaintext = gcm.doFinal(ciphertext);

        return mapper.readValue(plaintext, PaymentInstruction.class);
    }

    // OAEP with SHA-256 for BOTH digest and MGF1 (JDK defaults MGF1 to SHA-1)
    private static OAEPParameterSpec oaepParams() {
        return new OAEPParameterSpec("SHA-256", "MGF1",
                MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
    }

    // SHA-256 fingerprint of the ciphertext = idempotency key
    public String sha256Hex(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }
}
