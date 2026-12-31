package com.relay.mesh;

import com.relay.models.Peer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maintains the registry of discovered and connected peers in the local mesh neighborhood.
 */
public class PeerRegistry {

    private final Map<String, Peer> peers = new ConcurrentHashMap<>();

    public void registerOrUpdate(Peer peer) {
        if (peer == null || peer.getPeerId() == null) {
            return;
        }
        peer.setLastSeenTimestamp(System.currentTimeMillis());
        peers.put(peer.getPeerId(), peer);
    }

    public void markConnected(String peerId, boolean connected) {
        Peer peer = peers.get(peerId);
        if (peer != null) {
            peer.setConnected(connected);
            peer.setLastSeenTimestamp(System.currentTimeMillis());
        }
    }

    public Peer getPeer(String peerId) {
        return peers.get(peerId);
    }

    public List<Peer> getAllPeers() {
        return new ArrayList<>(peers.values());
    }

    public List<Peer> getConnectedPeers() {
        List<Peer> result = new ArrayList<>();
        for (Peer peer : peers.values()) {
            if (peer.isConnected()) {
                result.add(peer);
            }
        }
        return result;
    }

    public void removePeer(String peerId) {
        peers.remove(peerId);
    }
}
