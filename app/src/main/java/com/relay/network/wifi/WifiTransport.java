package com.relay.network.wifi;

import com.relay.models.Peer;
import com.relay.network.Transport;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TCP Socket transport used over Wi-Fi Direct (P2P) links.
 */
public class WifiTransport implements Transport {

    private Socket socket;
    private final String host;
    private final int port;
    private final Listener listener;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private String remotePeerId;
    private BufferedWriter writer;

    /**
     * Client constructor: connects to the Wi-Fi Direct group owner.
     */
    public WifiTransport(String host, int port, String initialPeerId, Listener listener) {
        this.host = host;
        this.port = port;
        this.remotePeerId = initialPeerId;
        this.listener = listener;
    }

    /**
     * Server-accepted socket constructor.
     */
    public WifiTransport(Socket acceptedSocket, String initialPeerId, Listener listener) {
        this.socket = acceptedSocket;
        this.host = acceptedSocket.getInetAddress() != null ? acceptedSocket.getInetAddress().getHostAddress() : "";
        this.port = acceptedSocket.getPort();
        this.remotePeerId = initialPeerId;
        this.listener = listener;
    }

    @Override
    public Peer.TransportType getType() {
        return Peer.TransportType.WIFI_DIRECT;
    }

    @Override
    public boolean isConnected() {
        return connected.get() && socket != null && socket.isConnected() && !socket.isClosed();
    }

    @Override
    public String getRemotePeerId() {
        return remotePeerId;
    }

    @Override
    public void setRemotePeerId(String peerId) {
        this.remotePeerId = peerId;
    }

    public void start() {
        ThreadManager.network().execute(() -> {
            try {
                if (socket == null) {
                    socket = new Socket();
                    socket.connect(new InetSocketAddress(host, port), Constants.SOCKET_TIMEOUT_MS);
                }
                connected.set(true);
                writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

                Peer peer = new Peer(remotePeerId, "Wi-Fi Peer (" + host + ")", host + ":" + port, Peer.TransportType.WIFI_DIRECT);
                peer.setConnected(true);

                if (listener != null) {
                    listener.onConnected(peer, this);
                }

                String line;
                while (connected.get() && (line = reader.readLine()) != null) {
                    if (!line.isEmpty() && listener != null) {
                        listener.onDataReceived(remotePeerId, line);
                    }
                }
            } catch (IOException e) {
                if (connected.get() && listener != null) {
                    listener.onDisconnected(remotePeerId, e.getMessage());
                }
            } finally {
                close();
            }
        });
    }

    @Override
    public synchronized boolean send(String rawJsonPacket) {
        if (!isConnected() || writer == null) {
            return false;
        }
        try {
            writer.write(rawJsonPacket);
            writer.newLine();
            writer.flush();
            return true;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    @Override
    public void close() {
        if (connected.getAndSet(false)) {
            if (listener != null) {
                listener.onDisconnected(remotePeerId, "Closed");
            }
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }

    /**
     * Accepts incoming TCP socket connections on the Wi-Fi Direct port.
     */
    public static class ServerLoop {
        private ServerSocket serverSocket;
        private final int port;
        private final Listener listener;
        private final AtomicBoolean running = new AtomicBoolean(true);

        public ServerLoop(int port, Listener listener) {
            this.port = port;
            this.listener = listener;
        }

        public void start() {
            ThreadManager.network().execute(() -> {
                try {
                    serverSocket = new ServerSocket(port);
                    while (running.get()) {
                        Socket client = serverSocket.accept();
                        String host = client.getInetAddress() != null ? client.getInetAddress().getHostAddress() : "unknown";
                        WifiTransport transport = new WifiTransport(client, "wifi_" + host, listener);
                        transport.start();
                    }
                } catch (IOException ignored) {
                }
            });
        }

        public void stop() {
            running.set(false);
            try {
                if (serverSocket != null) {
                    serverSocket.close();
                }
            } catch (IOException ignored) {
            }
        }
    }
}
