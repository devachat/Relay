package com.relay.mesh;

import com.relay.models.Packet;
import com.relay.network.ConnectionManager;

/**
 * Implements controlled flooding with TTL and duplicate packet detection.
 * Intermediate hops forward encrypted packets without inspecting or decrypting payloads.
 */
public class MessageRouter {

    public interface LocalDeliveryListener {
        void onLocalPacketDelivered(String fromPeerId, Packet packet);
    }

    private final String localUserId;
    private final PacketCache packetCache;
    private final ConnectionManager connectionManager;
    private LocalDeliveryListener deliveryListener;

    public MessageRouter(String localUserId, PacketCache packetCache, ConnectionManager connectionManager) {
        this.localUserId = localUserId;
        this.packetCache = packetCache;
        this.connectionManager = connectionManager;
    }

    public void setDeliveryListener(LocalDeliveryListener listener) {
        this.deliveryListener = listener;
    }

    /**
     * Routes an outgoing packet originated by this device.
     * Sends directly if connected to the destination, otherwise floods to all connected peers.
     */
    public boolean routeOutgoing(Packet packet) {
        packetCache.markSeenIfNew(packet.getPacketId());
        if (connectionManager.isConnected(packet.getDestinationId())) {
            return connectionManager.sendPacket(packet.getDestinationId(), packet);
        }
        return connectionManager.broadcastPacket(packet, null) > 0;
    }

    /**
     * Handles an incoming packet from a neighbor peer.
     * Drops duplicates, delivers packets addressed to this device (or broadcast),
     * and forwards multi-hop packets while TTL > 0.
     */
    public void handleIncoming(String fromPeerId, Packet packet) {
        if (packet == null || !packetCache.markSeenIfNew(packet.getPacketId())) {
            return; // Duplicate or invalid packet
        }

        boolean isBroadcast = "*".equals(packet.getDestinationId());
        boolean isForMe = localUserId.equals(packet.getDestinationId()) || isBroadcast;

        if (isForMe) {
            if (deliveryListener != null) {
                deliveryListener.onLocalPacketDelivered(fromPeerId, packet);
            }
            if (!isBroadcast) {
                return;
            }
        }

        // Intermediate hop: decrement TTL and forward to other peers without decrypting payload
        if (packet.decrementTtl()) {
            if (connectionManager.isConnected(packet.getDestinationId())) {
                connectionManager.sendPacket(packet.getDestinationId(), packet);
            } else {
                connectionManager.broadcastPacket(packet, fromPeerId);
            }
        }
    }
}
