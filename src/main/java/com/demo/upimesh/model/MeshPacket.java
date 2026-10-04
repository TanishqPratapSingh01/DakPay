package com.demo.upimesh.model;

// One encrypted packet travelling through the mesh.
// Immutable: forwarding creates a NEW copy with TTL-1 and hops+1.
public class MeshPacket {
    private final String packetId;
    private final String encryptedKey;   // AES key, encrypted with server RSA public key
    private final String iv;             // AES-GCM initialisation vector
    private final String ciphertext;     // encrypted PaymentInstruction
    private final long createdAt;
    private final int ttl;               // time-to-live: dies after too many hops
    private final int hops;              // how many hops it has taken so far

    public MeshPacket(String packetId, String encryptedKey, String iv,
                      String ciphertext, long createdAt, int ttl) {
        this(packetId, encryptedKey, iv, ciphertext, createdAt, ttl, 0);
    }

    public MeshPacket(String packetId, String encryptedKey, String iv,
                      String ciphertext, long createdAt, int ttl, int hops) {
        this.packetId = packetId;
        this.encryptedKey = encryptedKey;
        this.iv = iv;
        this.ciphertext = ciphertext;
        this.createdAt = createdAt;
        this.ttl = ttl;
        this.hops = hops;
    }

    // "One hop forward" — returns a new packet, original stays untouched
    public MeshPacket hop() {
        return new MeshPacket(packetId, encryptedKey, iv, ciphertext,
                createdAt, ttl - 1, hops + 1);
    }

    public String getPacketId()      { return packetId; }
    public String getEncryptedKey()  { return encryptedKey; }
    public String getIv()            { return iv; }
    public String getCiphertext()    { return ciphertext; }
    public long getCreatedAt()       { return createdAt; }
    public int getTtl()              { return ttl; }
    public int getHops()             { return hops; }
}
