package com.relay.models;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Represents a local or remote Relay user/contact.
 */
@Entity(tableName = "users")
public class User {

    @PrimaryKey
    @NonNull
    private String userId;

    private String displayName;
    private String identityPublicKey; // Base64-encoded Ed25519 public key
    private String kemPublicKey;      // Base64-encoded ML-KEM public key
    private boolean verified;         // True if verified via QR code
    private long lastSeenTimestamp;

    public User() {
        this.userId = "";
    }

    @Ignore
    public User(@NonNull String userId, String displayName, String identityPublicKey, String kemPublicKey) {
        this.userId = userId;
        this.displayName = displayName;
        this.identityPublicKey = identityPublicKey;
        this.kemPublicKey = kemPublicKey;
        this.verified = false;
        this.lastSeenTimestamp = System.currentTimeMillis();
    }

    @NonNull
    public String getUserId() {
        return userId;
    }

    public void setUserId(@NonNull String userId) {
        this.userId = userId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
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

    public boolean isVerified() {
        return verified;
    }

    public void setVerified(boolean verified) {
        this.verified = verified;
    }

    public long getLastSeenTimestamp() {
        return lastSeenTimestamp;
    }

    public void setLastSeenTimestamp(long lastSeenTimestamp) {
        this.lastSeenTimestamp = lastSeenTimestamp;
    }
}
