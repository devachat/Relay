package com.relay.network;

import com.relay.models.Peer;

/**
 * Abstraction for a point-to-point device transport link (Bluetooth or Wi-Fi Direct).
 */
public interface Transport {

    interface Listener {
        void onConnected(Peer peer, Transport transport);

        void onDataReceived(String peerId, String rawJsonPacket);

        void onDisconnected(String peerId, String reason);
    }

    Peer.TransportType getType();

    boolean isConnected();

    String getRemotePeerId();

    void setRemotePeerId(String peerId);

    boolean send(String rawJsonPacket);

    void close();
}
