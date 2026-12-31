package com.relay.network.bluetooth;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;

import com.relay.models.Peer;
import com.relay.network.Transport;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * RFCOMM Bluetooth transport using length-free newline-delimited JSON packet framing.
 */
public class BluetoothTransport implements Transport {

    private final BluetoothSocket socket;
    private final Listener listener;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private String remotePeerId;
    private BufferedWriter writer;

    public BluetoothTransport(BluetoothSocket socket, String initialPeerId, Listener listener) {
        this.socket = socket;
        this.remotePeerId = initialPeerId;
        this.listener = listener;
    }

    @Override
    public Peer.TransportType getType() {
        return Peer.TransportType.BLUETOOTH;
    }

    @Override
    public boolean isConnected() {
        return connected.get() && socket != null && socket.isConnected();
    }

    @Override
    public String getRemotePeerId() {
        return remotePeerId;
    }

    @Override
    public void setRemotePeerId(String peerId) {
        this.remotePeerId = peerId;
    }

    @SuppressLint("MissingPermission")
    public void start() {
        ThreadManager.network().execute(() -> {
            try {
                if (!socket.isConnected()) {
                    socket.connect();
                }
                connected.set(true);
                writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

                BluetoothDevice device = socket.getRemoteDevice();
                String name = device != null && device.getName() != null ? device.getName() : "Bluetooth Peer";
                String address = device != null ? device.getAddress() : "";
                Peer peer = new Peer(remotePeerId, name, address, Peer.TransportType.BLUETOOTH);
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
     * Accepts incoming Bluetooth RFCOMM connections in a background loop.
     */
    @SuppressLint("MissingPermission")
    public static class ServerLoop {
        private final BluetoothServerSocket serverSocket;
        private final Listener listener;
        private final AtomicBoolean running = new AtomicBoolean(true);

        public ServerLoop(BluetoothServerSocket serverSocket, Listener listener) {
            this.serverSocket = serverSocket;
            this.listener = listener;
        }

        public void start() {
            ThreadManager.network().execute(() -> {
                while (running.get()) {
                    try {
                        BluetoothSocket clientSocket = serverSocket.accept();
                        if (clientSocket != null) {
                            String tempId = "bt_" + clientSocket.getRemoteDevice().getAddress();
                            BluetoothTransport transport = new BluetoothTransport(clientSocket, tempId, listener);
                            transport.start();
                        }
                    } catch (IOException e) {
                        if (running.get()) {
                            break;
                        }
                    }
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
