package com.demo.upimesh.web;

import com.demo.upimesh.model.MeshPacket;
import com.demo.upimesh.service.ActivityLog;
import com.demo.upimesh.service.BridgeIngestionService;
import org.springframework.web.bind.annotation.*;

/**
 * The endpoint a bridge phone calls once it gets internet.
 * The dashboard's "Bridge Upload" button uses /api/mesh/flush internally,
 * but this is the real ingestion API an external client would POST to.
 */
@RestController
public class BridgeController {

    // JSON body of an encrypted packet (all base64)
    public record IngestRequest(String packetId, Long ttl, Long createdAt,
                                String encryptedKey, String iv, String ciphertext) {}

    private final BridgeIngestionService ingestion;
    private final ActivityLog activity;

    public BridgeController(BridgeIngestionService ingestion, ActivityLog activity) {
        this.ingestion = ingestion;
        this.activity = activity;
    }

    @PostMapping("/api/bridge/ingest")
    public BridgeIngestionService.IngestResult ingest(
            @RequestBody IngestRequest request,
            @RequestHeader(value = "X-Bridge-Node-Id", defaultValue = "unknown-bridge")
                    String bridgeNodeId,
            @RequestHeader(value = "X-Hop-Count", defaultValue = "0") int hopCount) {

        if (request.packetId() == null || request.ciphertext() == null) {
            return new BridgeIngestionService.IngestResult(
                    "INVALID", "Missing packetId or ciphertext", null, hopCount, bridgeNodeId);
        }

        MeshPacket packet = new MeshPacket(
                request.packetId(),
                request.encryptedKey(),
                request.iv(),
                request.ciphertext(),
                request.createdAt() == null ? System.currentTimeMillis() : request.createdAt(),
                request.ttl() == null ? 0 : request.ttl().intValue(),
                hopCount);

        BridgeIngestionService.IngestResult result = ingestion.ingest(packet, bridgeNodeId);
        activity.add("POST /api/bridge/ingest from " + bridgeNodeId + " → " + result.status());
        return result;
    }
}
