package com.demo.upimesh.service;

import org.springframework.stereotype.Service;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Two jobs:
 *  1) packet idempotency — same ciphertext delivered 3 times = settle ONCE
 *  2) nonce replay       — same payment instruction replayed = rejected
 *
 * Demo note: in-memory map only. A real system would use Redis.
 */
@Service
public class IdempotencyService {

    private final ConcurrentHashMap<String, Long> seenPackets = new ConcurrentHashMap<>();
    private final Set<String> seenNonces = ConcurrentHashMap.newKeySet();

    // Returns true only for the FIRST delivery of this packet hash
    public boolean claimPacket(String packetHash) {
        return seenPackets.putIfAbsent(packetHash, System.currentTimeMillis()) == null;
    }

    // Undo a claim if decryption/settlement failed (so a legit retry can work)
    public void releasePacket(String packetHash) {
        seenPackets.remove(packetHash);
    }

    // Returns true only the first time this nonce appears
    public boolean claimNonce(String nonce) {
        return seenNonces.add(nonce);
    }

    public void releaseNonce(String nonce) {
        seenNonces.remove(nonce);
    }

    public int packetCount()   { return seenPackets.size(); }
    public int nonceCount()    { return seenNonces.size(); }

    public void reset() {
        seenPackets.clear();
        seenNonces.clear();
    }
}
