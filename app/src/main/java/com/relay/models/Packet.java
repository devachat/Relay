package com.relay.models;

import java.util.UUID;

/**
 * Mesh network packet transmitted between Relay devices.
 * Intermediate hops inspect routing metadata (packetId, destinationId, ttl)
 * without decrypting the encrypted payload.
 */
public class Packet {

    public enum Type {
        HANDSHAKE,
        KEY_EXCHANGE,
        DATA,
        ACK
    }

    private String packetId;
    private String sourceId;
    private String destinationId;
    private Type type;
    private int ttl;
    private int hopCount;
    private long timestamp;
    private String payload;   // Base64 ciphertext or JSON control payload
    private String signature; // Base64 Ed25519 signature over packet fields

    public Packet() {
        this.packetId = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
        this.hopCount = 0;
    }

    public Packet(String sourceId, String destinationId, Type type, int ttl, String payload) {
        this();
        this.sourceId = sourceId;
        this.destinationId = destinationId;
        this.type = type;
        this.ttl = ttl;
        this.payload = payload;
    }

    public String getPacketId() {
        return packetId;
    }

    public void setPacketId(String packetId) {
        this.packetId = packetId;
    }

    public String getSourceId() {
        return sourceId;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    public String getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(String destinationId) {
        this.destinationId = destinationId;
    }

    public Type getType() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    public int getTtl() {
        return ttl;
    }

    public void setTtl(int ttl) {
        this.ttl = ttl;
    }

    public int getHopCount() {
        return hopCount;
    }

    public void setHopCount(int hopCount) {
        this.hopCount = hopCount;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public boolean decrementTtl() {
        if (ttl <= 0) {
            return false;
        }
        ttl--;
        hopCount++;
        return true;
    }
}
