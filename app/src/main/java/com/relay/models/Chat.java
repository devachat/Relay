package com.relay.models;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Represents a 1-to-1 conversation thread in Relay.
 */
@Entity(tableName = "chats")
public class Chat {

    @PrimaryKey
    @NonNull
    private String chatId;

    @NonNull
    private String peerId;

    private String peerName;
    private String lastMessagePreview;
    private long lastMessageTimestamp;
    private int unreadCount;

    public Chat() {
        this.chatId = "";
        this.peerId = "";
    }

    @Ignore
    public Chat(@NonNull String chatId, @NonNull String peerId, String peerName) {
        this.chatId = chatId;
        this.peerId = peerId;
        this.peerName = peerName;
        this.lastMessagePreview = "";
        this.lastMessageTimestamp = System.currentTimeMillis();
        this.unreadCount = 0;
    }

    @NonNull
    public String getChatId() {
        return chatId;
    }

    public void setChatId(@NonNull String chatId) {
        this.chatId = chatId;
    }

    @NonNull
    public String getPeerId() {
        return peerId;
    }

    public void setPeerId(@NonNull String peerId) {
        this.peerId = peerId;
    }

    public String getPeerName() {
        return peerName;
    }

    public void setPeerName(String peerName) {
        this.peerName = peerName;
    }

    public String getLastMessagePreview() {
        return lastMessagePreview;
    }

    public void setLastMessagePreview(String lastMessagePreview) {
        this.lastMessagePreview = lastMessagePreview;
    }

    public long getLastMessageTimestamp() {
        return lastMessageTimestamp;
    }

    public void setLastMessageTimestamp(long lastMessageTimestamp) {
        this.lastMessageTimestamp = lastMessageTimestamp;
    }

    public int getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(int unreadCount) {
        this.unreadCount = unreadCount;
    }
}
