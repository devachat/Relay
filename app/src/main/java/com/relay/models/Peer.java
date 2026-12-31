package com.relay.models;

/**
 * Represents a discovered or connected nearby/mesh peer.
 */
public class Peer {

    public enum TransportType {
        INTERNET,
        BLUETOOTH,
        WIFI_DIRECT,
        UNKNOWN
    }

    private String peerId;
    private String deviceName;
    private String deviceAddress; // MAC address or IP:port
    private TransportType transportType;
    private boolean connected;
    private int rssi;
    private long lastSeenTimestamp;
    private String identityPublicKey;
    private String kemPublicKey;

    public Peer(String peerId, String deviceName, String deviceAddress, TransportType transportType) {
        this.peerId = peerId;
        this.deviceName = deviceName;
        this.deviceAddress = deviceAddress;
        this.transportType = transportType;
        this.connected = false;
        this.rssi = 0;
        this.lastSeenTimestamp = System.currentTimeMillis();
    }

    public String getPeerId() {
        return peerId;
    }

    public void setPeerId(String peerId) {
        this.peerId = peerId;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    public String getDeviceAddress() {
        return deviceAddress;
    }

    public void setDeviceAddress(String deviceAddress) {
        this.deviceAddress = deviceAddress;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public boolean isConnected() {
        return connected;
    }

    public void setConnected(boolean connected) {
        this.connected = connected;
    }

    public int getRssi() {
        return rssi;
    }

    public void setRssi(int rssi) {
        this.rssi = rssi;
    }

    public long getLastSeenTimestamp() {
        return lastSeenTimestamp;
    }

    public void setLastSeenTimestamp(long lastSeenTimestamp) {
        this.lastSeenTimestamp = lastSeenTimestamp;
    }

    public String getIdentityPublicKey() {
        return identityPublicKey;
    }

    public void setIdentityPublicKey(String identityPublicKey) {
        this.identityPublicKey = identityPublicKey;
    }

    public String getKemPublicKey() {
        return kemPublicKey;
    }

    public void setKemPublicKey(String kemPublicKey) {
        this.kemPublicKey = kemPublicKey;
    }
}
