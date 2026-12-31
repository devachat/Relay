package com.relay.network.internet;

import com.relay.models.Peer;
import com.relay.network.Transport;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * WebSocket transport connecting to an internet Relay server for cross-city messaging
 * and hybrid offline-to-online mesh bridging.
 */
public class InternetTransport implements Transport {

    private final String relayUrl;
    private final String localUserId;
    private final Listener listener;
    private final OkHttpClient client;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean manuallyClosed = new AtomicBoolean(false);
    private WebSocket webSocket;

    public InternetTransport(String relayUrl, String localUserId, Listener listener) {
        this.relayUrl = relayUrl;
        this.localUserId = localUserId;
        this.listener = listener;
        this.client = new OkHttpClient.Builder()
                .pingInterval(20, TimeUnit.SECONDS)
                .build();
    }

    public void start() {
        if (relayUrl == null || relayUrl.trim().isEmpty()) {
            return;
        }
        manuallyClosed.set(false);
        Request request = new Request.Builder().url(relayUrl.trim()).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket ws, Response response) {
                connected.set(true);
                ws.send("{\"register\":\"" + localUserId + "\"}");
                if (listener != null) {
                    Peer relayPeer = new Peer(
                            Constants.INTERNET_RELAY_PEER_ID,
                            "Internet Relay",
                            relayUrl,
                            Peer.TransportType.INTERNET
                    );
                    relayPeer.setConnected(true);
                    listener.onConnected(relayPeer, InternetTransport.this);
                }
            }

            @Override
            public void onMessage(WebSocket ws, String text) {
                if (text != null && !text.isEmpty() && listener != null) {
                    listener.onDataReceived(Constants.INTERNET_RELAY_PEER_ID, text);
                }
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                if (connected.getAndSet(false) && listener != null) {
                    listener.onDisconnected(Constants.INTERNET_RELAY_PEER_ID, reason);
                }
                scheduleReconnect();
            }

            @Override
            public void onFailure(WebSocket ws, Throwable t, Response response) {
                if (connected.getAndSet(false) && listener != null) {
                    listener.onDisconnected(Constants.INTERNET_RELAY_PEER_ID, t.getMessage());
                }
                scheduleReconnect();
            }
        });
    }

    @Override
    public Peer.TransportType getType() {
        return Peer.TransportType.INTERNET;
    }

    @Override
    public boolean isConnected() {
        return connected.get() && webSocket != null;
    }

    @Override
    public String getRemotePeerId() {
        return Constants.INTERNET_RELAY_PEER_ID;
    }

    @Override
    public void setRemotePeerId(String peerId) {
        // Shared internet relay retains its fixed identifier
    }

    @Override
    public boolean send(String rawJsonPacket) {
        if (!isConnected()) {
            return false;
        }
        return webSocket.send(rawJsonPacket);
    }

    private void scheduleReconnect() {
        if (manuallyClosed.get()) {
            return;
        }
        ThreadManager.scheduled().schedule(() -> {
            if (!manuallyClosed.get() && !connected.get()) {
                start();
            }
        }, 5, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        manuallyClosed.set(true);
        connected.set(false);
        if (webSocket != null) {
            webSocket.close(1000, "Closed");
            webSocket = null;
        }
    }
}
