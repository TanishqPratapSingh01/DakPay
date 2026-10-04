package com.demo.upimesh.web;

import com.demo.upimesh.model.Account;
import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.model.PaymentTransaction;
import com.demo.upimesh.repo.AccountRepository;
import com.demo.upimesh.repo.TransactionRepository;
import com.demo.upimesh.service.ActivityLog;
import com.demo.upimesh.service.BridgeIngestionService;
import com.demo.upimesh.service.DemoService;
import com.demo.upimesh.service.HybridCryptoService;
import com.demo.upimesh.service.IdempotencyService;
import com.demo.upimesh.service.MeshSimulatorService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// All dashboard-facing REST endpoints live here.
@RestController
@RequestMapping("/api")
public class ApiController {

    // JSON body for POST /api/demo/send
    public record DemoSendRequest(String sender, String receiver, BigDecimal amount, String pin) {}

    private final DemoService demo;
    private final MeshSimulatorService mesh;
    private final BridgeIngestionService ingestion;
    private final IdempotencyService idempotency;
    private final HybridCryptoService crypto;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ActivityLog activity;

    public ApiController(DemoService demo, MeshSimulatorService mesh,
                         BridgeIngestionService ingestion, IdempotencyService idempotency,
                         HybridCryptoService crypto, AccountRepository accounts,
                         TransactionRepository transactions, ActivityLog activity) {
        this.demo = demo;
        this.mesh = mesh;
        this.ingestion = ingestion;
        this.idempotency = idempotency;
        this.crypto = crypto;
        this.accounts = accounts;
        this.transactions = transactions;
        this.activity = activity;
    }

    // GET /api/server-key — the RSA public key clients would encrypt to
    @GetMapping("/server-key")
    public Map<String, String> serverKey() {
        return Map.of("algorithm", "RSA-2048 / OAEP-SHA256",
                "publicKey", crypto.getPublicKeyBase64());
    }

    // GET /api/accounts — balances
    @GetMapping("/accounts")
    public List<Account> accounts() {
        return accounts.findAll();
    }

    // GET /api/transactions — ledger (newest first)
    @GetMapping("/transactions")
    public List<PaymentTransaction> transactions() {
        return transactions.findTop20ByOrderBySettledAtDesc();
    }

    // GET /api/activity — recent log lines (newest first)
    @GetMapping("/activity")
    public List<String> activity() {
        return activity.recent();
    }

    // GET /api/mesh/state — devices, packets, idempotency cache size
    @GetMapping("/mesh/state")
    public Map<String, Object> meshState() {
        List<Map<String, Object>> deviceList = new ArrayList<>();
        int totalPackets = 0;

        for (MeshSimulatorService.VirtualDevice device : mesh.devices()) {
            List<Map<String, Object>> packetList = new ArrayList<>();
            for (MeshPacket packet : device.packets()) {
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("packetId", packet.getPacketId());
                p.put("ttl", packet.getTtl());
                p.put("hops", packet.getHops());
                packetList.add(p);
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id", device.getId());
            d.put("internet", device.hasInternet());
            d.put("packets", packetList);
            deviceList.add(d);
            totalPackets += packetList.size();
        }

        Map<String, Object> state = new LinkedHashMap<>();
        state.put("devices", deviceList);
        state.put("totalPackets", totalPackets);
        state.put("idempotencyEntries", idempotency.packetCount());
        state.put("nonceEntries", idempotency.nonceCount());
        return state;
    }

    // POST /api/demo/send — create + encrypt + inject a payment
    @PostMapping("/demo/send")
    public Map<String, Object> send(@RequestBody DemoSendRequest request) {
        MeshPacket packet = demo.createPayment(
                request.sender(), request.receiver(), request.amount(), request.pin());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "ENCRYPTED_AND_INJECTED");
        out.put("packetId", packet.getPacketId());
        out.put("ttl", packet.getTtl());
        return out;
    }

    // POST /api/mesh/gossip — one forwarding round
    @PostMapping("/mesh/gossip")
    public Map<String, Object> gossip() {
        int moved = mesh.gossipRound();
        return Map.of("moved", moved);
    }

    // POST /api/mesh/flush — bridge uploads everything it holds
    @PostMapping("/mesh/flush")
    public List<BridgeIngestionService.IngestResult> flush() {
        List<MeshPacket> packets = mesh.takeFromBridge();
        List<BridgeIngestionService.IngestResult> results = new ArrayList<>();
        for (MeshPacket packet : packets) {
            BridgeIngestionService.IngestResult result =
                    ingestion.ingest(packet, "phone-bridge-42");
            results.add(result);
            activity.add("Bridge upload " + packet.getPacketId().substring(0, 8)
                    + " → " + result.status());
        }
        if (results.isEmpty()) {
            activity.add("Bridge upload: nothing to send (run gossip until the bridge holds it)");
        }
        return results;
    }

    // POST /api/mesh/reset — clear mesh + idempotency cache (balances keep their values;
    // restart the app to reset balances, the H2 database is in-memory)
    @PostMapping("/mesh/reset")
    public Map<String, String> reset() {
        mesh.reset();
        idempotency.reset();
        activity.add("Mesh + idempotency state reset");
        return Map.of("status", "RESET");
    }
}
