package com.relay.utils;

import java.util.UUID;

/**
 * Application-wide constants for Relay networking, mesh routing, and crypto.
 */
public final class Constants {

    private Constants() {
    }

    // Mesh & Routing
    public static final int DEFAULT_PACKET_TTL = 5;
    public static final int MAX_PACKET_CACHE_SIZE = 1000;
    public static final long PACKET_CACHE_EXPIRY_MS = 10 * 60 * 1000L; // 10 minutes
    public static final int MAX_MESSAGE_RETRIES = 5;
    public static final long RETRY_INTERVAL_MS = 15_000L;

    // Rate Limiting & Peer Access Control
    public static final int MAX_CONNECTED_PEERS = 20;
    public static final int MAX_PACKETS_PER_WINDOW = 30;
    public static final long RATE_LIMIT_WINDOW_MS = 10_000L;
    public static final int MAX_RATE_LIMIT_VIOLATIONS = 3;
    public static final long TEMP_BLOCK_DURATION_MS = 60_000L;

    // Network & Transport
    public static final UUID RELAY_BLUETOOTH_UUID = UUID.fromString("8a9e6c10-5b3f-4c2a-9e1d-7f2a8b4c9d01");
    public static final String RELAY_BLUETOOTH_SERVICE_NAME = "RelayMeshService";
    public static final int WIFI_DIRECT_PORT = 8988;
    public static final int SOCKET_TIMEOUT_MS = 10_000;
    // Replace with your deployed WebSocket relay server URL (e.g. wss://your-app.onrender.com)
    public static final String INTERNET_RELAY_URL = "wss://relay-lts8.onrender.com";
    public static final String INTERNET_RELAY_PEER_ID = "internet_relay";

    // Cryptography
    public static final String AES_TRANSFORMATION = "AES/GCM/NoPadding";
    public static final int AES_KEY_SIZE_BITS = 256;
    public static final int GCM_IV_LENGTH_BYTES = 12;
    public static final int GCM_TAG_LENGTH_BITS = 128;
    public static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    public static final String MASTER_KEY_ALIAS = "relay_master_key";

    // Foreground Service & Notifications
    public static final String NOTIFICATION_CHANNEL_SERVICE = "relay_service_channel";
    public static final String NOTIFICATION_CHANNEL_MESSAGES = "relay_messages_channel";
    public static final int SERVICE_NOTIFICATION_ID = 1001;

    // Preferences
    public static final String PREFS_NAME = "relay_prefs";
    public static final String PREF_USER_ID = "user_id";
    public static final String PREF_DISPLAY_NAME = "display_name";
    public static final String PREF_PHONE_NUMBER = "phone_number";
    public static final String PREF_IS_LOGGED_IN = "is_logged_in";
    public static final String PREF_IDENTITY_PRIVATE_KEY = "identity_private_key";
    public static final String PREF_IDENTITY_PUBLIC_KEY = "identity_public_key";
}
