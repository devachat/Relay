package com.relay.network;

import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.utils.Constants;
import com.relay.utils.JsonUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages active Transport links keyed by peerId, handles peer ID re-binding
 * after handshake, and dispatches incoming packets to the mesh/messaging layers.
 */
public class ConnectionManager implements Transport.Listener {

    public interface PacketCallback {
        void onPacketReceived(String fromPeerId, Packet packet);

        void onPeerConnected(Peer peer);

        void onPeerDisconnected(String peerId);
    }

    private final Map<String, Transport> activeTransports = new ConcurrentHashMap<>();
    private final RateLimiter rateLimiter;
    private PacketCallback packetCallback;

    public ConnectionManager() {
        this(new RateLimiter());
    }

    public ConnectionManager(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    public RateLimiter getRateLimiter() {
        return rateLimiter;
    }

    public void setPacketCallback(PacketCallback callback) {
        this.packetCallback = callback;
    }

    @Override
    public void onConnected(Peer peer, Transport transport) {
        if (!rateLimiter.canAcceptPeer(peer.getPeerId(), activeTransports.size())) {
            transport.close();
            return;
        }
        Transport existing = activeTransports.get(peer.getPeerId());
        if (existing != null && existing.isConnected()) {
            // Prefer Wi-Fi Direct over Bluetooth
            if (existing.getType() == Peer.TransportType.WIFI_DIRECT
                    && transport.getType() == Peer.TransportType.BLUETOOTH) {
                transport.close();
                return;
            }
            if (existing.getType() == Peer.TransportType.BLUETOOTH
                    && transport.getType() == Peer.TransportType.WIFI_DIRECT) {
                existing.close();
            }
        }
        activeTransports.put(peer.getPeerId(), transport);
        if (packetCallback != null) {
            packetCallback.onPeerConnected(peer);
        }
    }

    @Override
    public void onDataReceived(String peerId, String rawJsonPacket) {
        if (!rateLimiter.allowPacket(peerId)) {
            if (rateLimiter.isBlockedOrBanned(peerId)) {
                Transport blockedTransport = activeTransports.remove(peerId);
                if (blockedTransport != null) {
                    blockedTransport.close();
                }
            }
            return;
        }
        Packet packet = JsonUtils.fromJson(rawJsonPacket, Packet.class);
        if (packet == null) {
            return;
        }
        // If a direct neighbor (hopCount == 0) sent a packet with its logical Relay userId, re-key transport from temp ID
        if (!Constants.INTERNET_RELAY_PEER_ID.equals(peerId)
                && packet.getSourceId() != null
                && !packet.getSourceId().equals(peerId)) {
            if (rateLimiter.isBlockedOrBanned(packet.getSourceId())) {
                if (packet.getHopCount() == 0) {
                    Transport blocked = activeTransports.remove(peerId);
                    if (blocked != null) {
                        blocked.close();
                    }
                }
                return;
            }
            if (packet.getHopCount() == 0) {
                Transport transport = activeTransports.remove(peerId);
                if (transport != null) {
                    transport.setRemotePeerId(packet.getSourceId());
                    activeTransports.put(packet.getSourceId(), transport);
                    peerId = packet.getSourceId();
                }
            }
        }
        if (packetCallback != null) {
            packetCallback.onPacketReceived(peerId, packet);
        }
    }

    @Override
    public void onDisconnected(String peerId, String reason) {
        activeTransports.remove(peerId);
        if (packetCallback != null) {
            packetCallback.onPeerDisconnected(peerId);
        }
    }

    public boolean sendPacket(String peerId, Packet packet) {
        Transport transport = activeTransports.get(peerId);
        if (transport == null || !transport.isConnected()) {
            return false;
        }
        return transport.send(JsonUtils.toJson(packet));
    }

    public int broadcastPacket(Packet packet, String excludePeerId) {
        String json = JsonUtils.toJson(packet);
        int sentCount = 0;
        for (Map.Entry<String, Transport> entry : activeTransports.entrySet()) {
            if (excludePeerId != null && excludePeerId.equals(entry.getKey())) {
                continue;
            }
            Transport transport = entry.getValue();
            if (transport.isConnected() && transport.send(json)) {
                sentCount++;
            }
        }
        return sentCount;
    }

    public List<String> getConnectedPeerIds() {
        return new ArrayList<>(activeTransports.keySet());
    }

    public boolean isConnected(String peerId) {
        Transport t = activeTransports.get(peerId);
        return t != null && t.isConnected();
    }

    public Transport getTransport(String peerId) {
        return activeTransports.get(peerId);
    }

    public void closeAll() {
        for (Transport transport : activeTransports.values()) {
            transport.close();
        }
        activeTransports.clear();
    }
}
