package com.relay.models;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Represents a persisted chat message stored in the local Room database.
 */
@Entity(tableName = "messages")
public class Message {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_SENT = 1;
    public static final int STATUS_DELIVERED = 2;
    public static final int STATUS_FAILED = 3;

    @PrimaryKey
    @NonNull
    private String messageId;

    @NonNull
    private String chatId;

    @NonNull
    private String senderId;

    @NonNull
    private String recipientId;

    private String content;
    private long timestamp;
    private int status;
    private boolean isOutgoing;
    private int retryCount;

    public Message() {
        this.messageId = "";
        this.chatId = "";
        this.senderId = "";
        this.recipientId = "";
    }

    @Ignore
    public Message(@NonNull String messageId,
                   @NonNull String chatId,
                   @NonNull String senderId,
                   @NonNull String recipientId,
                   String content,
                   long timestamp,
                   int status,
                   boolean isOutgoing) {
        this.messageId = messageId;
        this.chatId = chatId;
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.content = content;
        this.timestamp = timestamp;
        this.status = status;
        this.isOutgoing = isOutgoing;
        this.retryCount = 0;
    }

    @NonNull
    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(@NonNull String messageId) {
        this.messageId = messageId;
    }

    @NonNull
    public String getChatId() {
        return chatId;
    }

    public void setChatId(@NonNull String chatId) {
        this.chatId = chatId;
    }

    @NonNull
    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(@NonNull String senderId) {
        this.senderId = senderId;
    }

    @NonNull
    public String getRecipientId() {
        return recipientId;
    }

    public void setRecipientId(@NonNull String recipientId) {
        this.recipientId = recipientId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public boolean isOutgoing() {
        return isOutgoing;
    }

    public void setOutgoing(boolean outgoing) {
        isOutgoing = outgoing;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }
}
