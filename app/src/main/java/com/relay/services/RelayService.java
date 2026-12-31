package com.relay.services;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

import androidx.annotation.Nullable;

import com.relay.crypto.CryptoManager;
import com.relay.database.RelayDatabase;
import com.relay.database.repositories.ChatRepository;
import com.relay.database.repositories.MessageRepository;
import com.relay.database.repositories.UserRepository;
import com.relay.mesh.MeshManager;
import com.relay.messaging.MessageManager;
import com.relay.models.Message;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;
import com.relay.network.NetworkManager;
import com.relay.network.RateLimiter;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Foreground background service that keeps Relay's mesh networking,
 * discovery, and encrypted messaging active while the app is running.
 */
public class RelayService extends Service {

    public class RelayBinder extends Binder {
        public RelayService getService() {
            return RelayService.this;
        }
    }

    private final IBinder binder = new RelayBinder();

    private NotificationHelper notificationHelper;
    private CryptoManager cryptoManager;
    private ConnectionManager connectionManager;
    private NetworkManager networkManager;
    private MeshManager meshManager;
    private MessageManager messageManager;

    private MessageRepository messageRepository;
    private ChatRepository chatRepository;
    private UserRepository userRepository;
    private final Map<String, Long> lastAttemptedAt = new ConcurrentHashMap<>();
    private static final long CONNECT_RETRY_COOLDOWN_MS = 10_000L;

    @Override
    public void onCreate() {
        super.onCreate();
        notificationHelper = new NotificationHelper(this);

        RelayDatabase db = RelayDatabase.getInstance(this);
        messageRepository = new MessageRepository(db);
        chatRepository = new ChatRepository(db);
        userRepository = new UserRepository(db);

        try {
            cryptoManager = new CryptoManager(this);
            connectionManager = new ConnectionManager(new RateLimiter(this));
            networkManager = new NetworkManager(this, connectionManager);
            meshManager = new MeshManager(
                    cryptoManager.getIdentityManager().getLocalUserId(),
                    connectionManager
            );
            messageManager = new MessageManager(
                    cryptoManager,
                    meshManager,
                    messageRepository,
                    chatRepository,
                    userRepository
            );

            networkManager.setDiscoveryCallback(peer -> {
                meshManager.onPeerDiscovered(peer);
                if (peer.getDeviceAddress() == null || connectionManager.isConnected(peer.getPeerId())) {
                    return;
                }
                long now = System.currentTimeMillis();
                Long lastAttempt = lastAttemptedAt.get(peer.getDeviceAddress());
                if (lastAttempt != null && (now - lastAttempt) < CONNECT_RETRY_COOLDOWN_MS) {
                    return;
                }
                lastAttemptedAt.put(peer.getDeviceAddress(), now);
                if (peer.getTransportType() == Peer.TransportType.WIFI_DIRECT
                        && networkManager.isWifiDirectAvailable()) {
                    networkManager.connectToPeer(peer);
                } else if (peer.getTransportType() == Peer.TransportType.BLUETOOTH) {
                    if (!networkManager.isWifiDirectAvailable()) {
                        networkManager.connectToPeer(peer);
                    } else {
                        // Prefer Wi-Fi Direct first; fall back to Bluetooth if Wi-Fi Direct doesn't connect
                        ThreadManager.scheduled().schedule(() -> {
                            if (!networkManager.hasActiveWifiConnection()
                                    && !connectionManager.isConnected(peer.getPeerId())) {
                                networkManager.connectToPeer(peer);
                            }
                        }, 3, TimeUnit.SECONDS);
                    }
                }
            });

            messageManager.addListener(new MessageManager.MessageListener() {
                @Override
                public void onMessageReceived(Message message) {
                    notificationHelper.showMessageNotification(message.getSenderId(), message.getContent());
                }

                @Override
                public void onMessageStatusUpdated(String messageId, int status) {
                }

                @Override
                public void onPeerSessionEstablished(String peerId) {
                }
            });

            meshManager.addListener(new MeshManager.MeshListener() {
                @Override
                public void onPacketForLocalDevice(String fromPeerId, com.relay.models.Packet packet) {
                }

                @Override
                public void onPeerConnected(Peer peer) {
                    updateForegroundNotification();
                }

                @Override
                public void onPeerDisconnected(String peerId) {
                    updateForegroundNotification();
                }
            });

            messageManager.start();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize RelayService", e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(
                Constants.SERVICE_NOTIFICATION_ID,
                notificationHelper.buildServiceNotification(0)
        );
        if (networkManager != null && cryptoManager != null) {
            networkManager.startAll(cryptoManager.getIdentityManager().getLocalUserId());
        }
        return START_STICKY;
    }

    private void updateForegroundNotification() {
        int count = meshManager != null ? meshManager.getPeerRegistry().getConnectedPeers().size() : 0;
        startForeground(
                Constants.SERVICE_NOTIFICATION_ID,
                notificationHelper.buildServiceNotification(count)
        );
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (messageManager != null) {
            messageManager.stop();
        }
        if (networkManager != null) {
            networkManager.stopAll();
        }
    }

    public void rescanPeers() {
        lastAttemptedAt.clear();
        if (networkManager != null) {
            if (cryptoManager != null) {
                networkManager.startInternetRelay(cryptoManager.getIdentityManager().getLocalUserId());
            }
            networkManager.startDiscoveryOnly();
        }
        if (messageManager != null) {
            messageManager.sendHandshake("*");
        }
    }

    public CryptoManager getCryptoManager() {
        return cryptoManager;
    }

    public NetworkManager getNetworkManager() {
        return networkManager;
    }

    public MeshManager getMeshManager() {
        return meshManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public MessageRepository getMessageRepository() {
        return messageRepository;
    }

    public ChatRepository getChatRepository() {
        return chatRepository;
    }

    public UserRepository getUserRepository() {
        return userRepository;
    }
}
