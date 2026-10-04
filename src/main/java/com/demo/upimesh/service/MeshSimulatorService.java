package com.demo.upimesh.service;

import com.demo.upimesh.model.MeshPacket;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The simulated offline mesh: 4 virtual phones arranged in a ring.
 *
 *   phone-pratap ──▶ phone-relay-1 ──▶ phone-relay-2 ──▶ phone-bridge-42 ──┐
 *        ▲                                                                  │
 *        └──────────────────────────────────────────────────────────────────┘
 *
 * One "gossip round" moves every packet exactly ONE hop forward.
 * phone-bridge-42 has internet, so a packet resting there can be uploaded.
 */
@Service
public class MeshSimulatorService {

    // A simulated phone. Nested class keeps the project small and readable.
    public static class VirtualDevice {
        private final String id;
        private final boolean hasInternet;
        private final Map<String, MeshPacket> packets = new ConcurrentHashMap<>();

        public VirtualDevice(String id, boolean hasInternet) {
            this.id = id;
            this.hasInternet = hasInternet;
        }

        public String getId()                     { return id; }
        public boolean hasInternet()              { return hasInternet; }
        public List<MeshPacket> packets()         { return List.copyOf(packets.values()); }
        public int packetCount()                  { return packets.size(); }

        void add(MeshPacket packet)               { packets.put(packet.getPacketId(), packet); }
        void remove(String packetId)              { packets.remove(packetId); }
        List<MeshPacket> snapshot()               { return new ArrayList<>(packets.values()); }
        List<MeshPacket> drainAll() {
            List<MeshPacket> all = new ArrayList<>(packets.values());
            packets.clear();
            return all;
        }
    }

    private final List<VirtualDevice> devices = new CopyOnWriteArrayList<>();
    private final ActivityLog activity;

    public MeshSimulatorService(ActivityLog activity) {
        this.activity = activity;
        reset();   // build the default 4-phone mesh at startup
    }

    // Rebuild the mesh (also used by POST /api/mesh/reset)
    public synchronized void reset() {
        devices.clear();
        devices.add(new VirtualDevice("phone-pratap", false));     // sender (offline)
        devices.add(new VirtualDevice("phone-relay-1", false));    // offline
        devices.add(new VirtualDevice("phone-relay-2", false));    // offline
        devices.add(new VirtualDevice("phone-bridge-42", true));   // has internet
        activity.add("Mesh reset: 4 devices online (1 bridge)");
    }

    public List<VirtualDevice> devices() {
        return devices;
    }

    // New encrypted packet enters the mesh at the sender's phone
    public synchronized void inject(MeshPacket packet) {
        devices.get(0).add(packet);
        activity.add("Packet " + shortId(packet.getPacketId())
                + " injected into phone-pratap (TTL " + packet.getTtl() + ")");
    }

    // One gossip round: every packet moves exactly one hop forward
    public synchronized int gossipRound() {
        int n = devices.size();

        // snapshot so no packet moves twice in the same round
        Map<String, List<MeshPacket>> before = new LinkedHashMap<>();
        for (VirtualDevice device : devices) {
            before.put(device.getId(), device.snapshot());
        }

        int moved = 0;
        for (int i = 0; i < n; i++) {
            VirtualDevice from = devices.get(i);
            VirtualDevice to = devices.get((i + 1) % n);   // ring order
            for (MeshPacket packet : before.get(from.getId())) {
                from.remove(packet.getPacketId());
                MeshPacket next = packet.hop();            // TTL - 1, hops + 1
                if (next.getTtl() <= 0) {
                    activity.add("Packet " + shortId(packet.getPacketId()) + " expired (TTL = 0)");
                } else {
                    to.add(next);
                    moved++;
                    activity.add("Hop: " + from.getId() + " → " + to.getId()
                            + " (TTL " + next.getTtl() + ", hops " + next.getHops() + ")");
                }
            }
        }
        activity.add("Gossip round finished: " + moved + " packet(s) moved");
        return moved;
    }

    // Bridge Upload: take everything the internet-connected phone is carrying
    public synchronized List<MeshPacket> takeFromBridge() {
        List<MeshPacket> held = new ArrayList<>();
        for (VirtualDevice device : devices) {
            if (device.hasInternet()) {
                held.addAll(device.drainAll());
            }
        }
        activity.add("Bridge drained " + held.size() + " packet(s) for upload");
        return held;
    }

    private static String shortId(String id) {
        return id.substring(0, 8);
    }
}
