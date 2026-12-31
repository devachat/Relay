package com.relay.network.bluetooth;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import com.relay.models.Peer;
import com.relay.network.Transport;
import com.relay.utils.Constants;
import com.relay.utils.PermissionHelper;

import java.io.IOException;

/**
 * Handles Bluetooth Classic discovery, paired device enumeration, and RFCOMM server/client setup.
 */
public class BluetoothDiscovery {

    public interface DiscoveryListener {
        void onPeerDiscovered(Peer peer);

        void onDiscoveryStateChanged(boolean discovering);
    }

    private final Context context;
    private final BluetoothAdapter bluetoothAdapter;
    private DiscoveryListener discoveryListener;
    private BluetoothTransport.ServerLoop serverLoop;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null && discoveryListener != null) {
                    String name = device.getName() != null ? device.getName() : "Unknown BT Device";
                    String peerId = "bt_" + device.getAddress();
                    Peer peer = new Peer(peerId, name, device.getAddress(), Peer.TransportType.BLUETOOTH);
                    short rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE);
                    if (rssi != Short.MIN_VALUE) {
                        peer.setRssi(rssi);
                    }
                    discoveryListener.onPeerDiscovered(peer);
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                if (discoveryListener != null) {
                    discoveryListener.onDiscoveryStateChanged(false);
                }
            }
        }
    };

    public BluetoothDiscovery(Context context) {
        this.context = context.getApplicationContext();
        BluetoothManager manager = (BluetoothManager) this.context.getSystemService(Context.BLUETOOTH_SERVICE);
        this.bluetoothAdapter = manager != null ? manager.getAdapter() : BluetoothAdapter.getDefaultAdapter();
    }

    public void setDiscoveryListener(DiscoveryListener listener) {
        this.discoveryListener = listener;
    }

    public boolean isBluetoothAvailable() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    @SuppressLint("MissingPermission")
    public void startDiscovery() {
        if (!isBluetoothAvailable() || !PermissionHelper.hasBluetoothPermissions(context)) {
            return;
        }
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothDevice.ACTION_FOUND);
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            context.registerReceiver(discoveryReceiver, filter);
            receiverRegistered = true;
        }
        if (bluetoothAdapter.isDiscovering()) {
            bluetoothAdapter.cancelDiscovery();
        }
        if (discoveryListener != null) {
            for (BluetoothDevice bonded : bluetoothAdapter.getBondedDevices()) {
                String name = bonded.getName() != null ? bonded.getName() : "Paired BT Device";
                discoveryListener.onPeerDiscovered(
                        new Peer("bt_" + bonded.getAddress(), name, bonded.getAddress(), Peer.TransportType.BLUETOOTH)
                );
            }
        }
        boolean started = bluetoothAdapter.startDiscovery();
        if (discoveryListener != null) {
            discoveryListener.onDiscoveryStateChanged(started);
        }
    }

    @SuppressLint("MissingPermission")
    public void stopDiscovery() {
        if (bluetoothAdapter != null && PermissionHelper.hasBluetoothPermissions(context) && bluetoothAdapter.isDiscovering()) {
            bluetoothAdapter.cancelDiscovery();
        }
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(discoveryReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
    }

    public boolean isServerRunning() {
        return serverLoop != null;
    }

    @SuppressLint("MissingPermission")
    public void startServer(Transport.Listener transportListener) {
        if (!isBluetoothAvailable() || !PermissionHelper.hasBluetoothPermissions(context)) {
            return;
        }
        stopServer();
        try {
            BluetoothServerSocket serverSocket = bluetoothAdapter.listenUsingInsecureRfcommWithServiceRecord(
                    Constants.RELAY_BLUETOOTH_SERVICE_NAME,
                    Constants.RELAY_BLUETOOTH_UUID
            );
            serverLoop = new BluetoothTransport.ServerLoop(serverSocket, transportListener);
            serverLoop.start();
        } catch (IOException ignored) {
        }
    }

    public void stopServer() {
        if (serverLoop != null) {
            serverLoop.stop();
            serverLoop = null;
        }
    }

    @SuppressLint("MissingPermission")
    public BluetoothTransport connectToDevice(String macAddress, Transport.Listener transportListener) {
        if (!isBluetoothAvailable() || !PermissionHelper.hasBluetoothPermissions(context)) {
            return null;
        }
        try {
            if (bluetoothAdapter.isDiscovering()) {
                bluetoothAdapter.cancelDiscovery();
            }
            BluetoothDevice device = bluetoothAdapter.getRemoteDevice(macAddress);
            BluetoothSocket socket = device.createInsecureRfcommSocketToServiceRecord(Constants.RELAY_BLUETOOTH_UUID);
            BluetoothTransport transport = new BluetoothTransport(socket, "bt_" + macAddress, transportListener);
            transport.start();
            return transport;
        } catch (IOException e) {
            return null;
        }
    }
}
