package com.relay.mesh;

import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Coordinates the mesh networking layer: peer registry, packet deduplication, and multi-hop routing.
 */
public class MeshManager implements ConnectionManager.PacketCallback {

    public interface MeshListener {
        void onPacketForLocalDevice(String fromPeerId, Packet packet);

        void onPeerConnected(Peer peer);

        void onPeerDisconnected(String peerId);
    }

    private final PeerRegistry peerRegistry;
    private final PacketCache packetCache;
    private final MessageRouter messageRouter;
    private final List<MeshListener> listeners = new ArrayList<>();

    public MeshManager(String localUserId, ConnectionManager connectionManager) {
        this.peerRegistry = new PeerRegistry();
        this.packetCache = new PacketCache();
        this.messageRouter = new MessageRouter(localUserId, packetCache, connectionManager);
        connectionManager.setPacketCallback(this);

        this.messageRouter.setDeliveryListener((fromPeerId, packet) -> {
            for (MeshListener listener : listeners) {
                listener.onPacketForLocalDevice(fromPeerId, packet);
            }
        });
    }

    public void addListener(MeshListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(MeshListener listener) {
        listeners.remove(listener);
    }

    public boolean sendPacket(Packet packet) {
        return messageRouter.routeOutgoing(packet);
    }

    public void onPeerDiscovered(Peer peer) {
        peerRegistry.registerOrUpdate(peer);
    }

    public PeerRegistry getPeerRegistry() {
        return peerRegistry;
    }

    public PacketCache getPacketCache() {
        return packetCache;
    }

    @Override
    public void onPacketReceived(String fromPeerId, Packet packet) {
        messageRouter.handleIncoming(fromPeerId, packet);
    }

    @Override
    public void onPeerConnected(Peer peer) {
        peerRegistry.registerOrUpdate(peer);
        peerRegistry.markConnected(peer.getPeerId(), true);
        for (MeshListener listener : listeners) {
            listener.onPeerConnected(peer);
        }
    }

    @Override
    public void onPeerDisconnected(String peerId) {
        peerRegistry.markConnected(peerId, false);
        for (MeshListener listener : listeners) {
            listener.onPeerDisconnected(peerId);
        }
    }
}
