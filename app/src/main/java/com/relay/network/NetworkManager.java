package com.relay.network;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.p2p.WifiP2pInfo;

import com.relay.models.Peer;
import com.relay.network.bluetooth.BluetoothDiscovery;
import com.relay.network.internet.InternetTransport;
import com.relay.network.wifi.WifiDiscovery;
import com.relay.utils.Constants;

/**
 * Coordinates Bluetooth and Wi-Fi Direct discovery and transport connections.
 */
public class NetworkManager {

    public interface DiscoveryCallback {
        void onPeerDiscovered(Peer peer);
    }

    private final Context context;
    private final BluetoothDiscovery bluetoothDiscovery;
    private final WifiDiscovery wifiDiscovery;
    private final ConnectionManager connectionManager;
    private InternetTransport internetTransport;
    private DiscoveryCallback discoveryCallback;

    public NetworkManager(Context context, ConnectionManager connectionManager) {
        this.context = context.getApplicationContext();
        this.connectionManager = connectionManager;
        this.bluetoothDiscovery = new BluetoothDiscovery(context);
        this.wifiDiscovery = new WifiDiscovery(context);

        this.bluetoothDiscovery.setDiscoveryListener(new BluetoothDiscovery.DiscoveryListener() {
            @Override
            public void onPeerDiscovered(Peer peer) {
                if (discoveryCallback != null) {
                    discoveryCallback.onPeerDiscovered(peer);
                }
            }

            @Override
            public void onDiscoveryStateChanged(boolean discovering) {
            }
        });

        this.wifiDiscovery.setTransportListener(connectionManager);
        this.wifiDiscovery.setDiscoveryListener(new WifiDiscovery.DiscoveryListener() {
            @Override
            public void onPeerDiscovered(Peer peer) {
                if (discoveryCallback != null) {
                    discoveryCallback.onPeerDiscovered(peer);
                }
            }

            @Override
            public void onGroupConnected(WifiP2pInfo info) {
            }
        });
    }

    public void setDiscoveryCallback(DiscoveryCallback callback) {
        this.discoveryCallback = callback;
    }

    public void startAll(String localUserId) {
        if (isInternetAvailable() && !Constants.INTERNET_RELAY_URL.isEmpty()) {
            startInternetRelay(localUserId);
        }
        bluetoothDiscovery.startServer(connectionManager);
        bluetoothDiscovery.startDiscovery();
        wifiDiscovery.startDiscovery();
    }

    public void startInternetRelay(String localUserId) {
        if (Constants.INTERNET_RELAY_URL.isEmpty() || !isInternetAvailable()) {
            return;
        }
        if (internetTransport == null || !internetTransport.isConnected()) {
            internetTransport = new InternetTransport(Constants.INTERNET_RELAY_URL, localUserId, connectionManager);
            internetTransport.start();
        }
    }

    public void startAll() {
        startAll("");
    }

    public void stopAll() {
        if (internetTransport != null) {
            internetTransport.close();
            internetTransport = null;
        }
        bluetoothDiscovery.stopDiscovery();
        bluetoothDiscovery.stopServer();
        wifiDiscovery.stopDiscovery();
        connectionManager.closeAll();
    }

    public boolean isInternetAvailable() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        Network active = cm.getActiveNetwork();
        if (active == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    public void startDiscoveryOnly() {
        if (!bluetoothDiscovery.isServerRunning()) {
            bluetoothDiscovery.startServer(connectionManager);
        }
        bluetoothDiscovery.startDiscovery();
        wifiDiscovery.startDiscovery();
    }

    public boolean isWifiDirectAvailable() {
        return wifiDiscovery.isWifiP2pAvailable();
    }

    public boolean hasActiveWifiConnection() {
        for (String peerId : connectionManager.getConnectedPeerIds()) {
            Transport t = connectionManager.getTransport(peerId);
            if (t != null && t.isConnected() && t.getType() == Peer.TransportType.WIFI_DIRECT) {
                return true;
            }
        }
        return false;
    }

    public void connectToPeer(Peer peer) {
        if (peer == null) return;
        if (peer.getTransportType() == Peer.TransportType.BLUETOOTH) {
            bluetoothDiscovery.connectToDevice(peer.getDeviceAddress(), connectionManager);
        } else if (peer.getTransportType() == Peer.TransportType.WIFI_DIRECT) {
            wifiDiscovery.connectToPeer(peer.getDeviceAddress());
        }
    }

    public ConnectionManager getConnectionManager() {
        return connectionManager;
    }
}
