package com.relay.messaging;

import com.relay.models.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Store-and-forward queue holding outbound messages awaiting delivery or retry.
 */
public class MessageQueue {

    private final Queue<Message> pendingQueue = new ConcurrentLinkedQueue<>();

    public void enqueue(Message message) {
        if (message == null) {
            return;
        }
        for (Message existing : pendingQueue) {
            if (existing.getMessageId().equals(message.getMessageId())) {
                return;
            }
        }
        pendingQueue.offer(message);
    }

    public void remove(String messageId) {
        if (messageId == null) {
            return;
        }
        pendingQueue.removeIf(m -> messageId.equals(m.getMessageId()));
    }

    public List<Message> snapshot() {
        return new ArrayList<>(pendingQueue);
    }

    public int size() {
        return pendingQueue.size();
    }

    public void clear() {
        pendingQueue.clear();
    }
}
