package com.relay.network.wifi;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.WpsInfo;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Looper;

import com.relay.models.Peer;
import com.relay.network.Transport;
import com.relay.utils.Constants;
import com.relay.utils.PermissionHelper;

/**
 * Manages Wi-Fi Direct (P2P) peer discovery, group formation, and socket transport startup.
 */
public class WifiDiscovery {

    public interface DiscoveryListener {
        void onPeerDiscovered(Peer peer);

        void onGroupConnected(WifiP2pInfo info);
    }

    private final Context context;
    private final WifiP2pManager manager;
    private final WifiP2pManager.Channel channel;
    private DiscoveryListener discoveryListener;
    private Transport.Listener transportListener;
    private WifiTransport.ServerLoop serverLoop;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver p2pReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String action = intent.getAction();
            if (WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION.equals(action)) {
                if (manager != null && channel != null && PermissionHelper.hasWifiPermissions(context)) {
                    manager.requestPeers(channel, peerList -> {
                        if (discoveryListener == null) return;
                        for (WifiP2pDevice device : peerList.getDeviceList()) {
                            String peerId = "wifi_" + device.deviceAddress;
                            Peer peer = new Peer(peerId, device.deviceName, device.deviceAddress, Peer.TransportType.WIFI_DIRECT);
                            discoveryListener.onPeerDiscovered(peer);
                        }
                    });
                }
            } else if (WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(action)) {
                if (manager == null || channel == null) return;
                NetworkInfo networkInfo = intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO);
                if (networkInfo != null && networkInfo.isConnected()) {
                    manager.requestConnectionInfo(channel, info -> {
                        if (discoveryListener != null) {
                            discoveryListener.onGroupConnected(info);
                        }
                        if (info.groupFormed && !info.isGroupOwner && info.groupOwnerAddress != null) {
                            String host = info.groupOwnerAddress.getHostAddress();
                            WifiTransport client = new WifiTransport(
                                    host,
                                    Constants.WIFI_DIRECT_PORT,
                                    "wifi_" + host,
                                    transportListener
                            );
                            client.start();
                        }
                    });
                }
            }
        }
    };

    public WifiDiscovery(Context context) {
        this.context = context.getApplicationContext();
        this.manager = (WifiP2pManager) this.context.getSystemService(Context.WIFI_P2P_SERVICE);
        this.channel = this.manager != null ? this.manager.initialize(this.context, Looper.getMainLooper(), null) : null;
    }

    public boolean isWifiP2pAvailable() {
        WifiManager wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        return manager != null && channel != null && wifiManager != null && wifiManager.isWifiEnabled();
    }

    public void setDiscoveryListener(DiscoveryListener listener) {
        this.discoveryListener = listener;
    }

    public void setTransportListener(Transport.Listener listener) {
        this.transportListener = listener;
    }

    @SuppressLint("MissingPermission")
    public void startDiscovery() {
        if (manager == null || channel == null || !PermissionHelper.hasWifiPermissions(context)) {
            return;
        }
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION);
            context.registerReceiver(p2pReceiver, filter);
            receiverRegistered = true;
        }
        startServer();
        manager.discoverPeers(channel, new WifiP2pManager.ActionListener() {
            @Override
            public void onSuccess() {
            }

            @Override
            public void onFailure(int reason) {
            }
        });
    }

    public void stopDiscovery() {
        if (manager != null && channel != null) {
            manager.stopPeerDiscovery(channel, null);
        }
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(p2pReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        stopServer();
    }

    public void startServer() {
        if (serverLoop == null) {
            serverLoop = new WifiTransport.ServerLoop(Constants.WIFI_DIRECT_PORT, transportListener);
            serverLoop.start();
        }
    }

    public void stopServer() {
        if (serverLoop != null) {
            serverLoop.stop();
            serverLoop = null;
        }
    }

    @SuppressLint("MissingPermission")
    public void connectToPeer(String deviceAddress) {
        if (manager == null || channel == null || !PermissionHelper.hasWifiPermissions(context)) {
            return;
        }
        WifiP2pConfig config = new WifiP2pConfig();
        config.deviceAddress = deviceAddress;
        config.wps.setup = WpsInfo.PBC;
        manager.connect(channel, config, new WifiP2pManager.ActionListener() {
            @Override
            public void onSuccess() {
            }

            @Override
            public void onFailure(int reason) {
            }
        });
    }
}
