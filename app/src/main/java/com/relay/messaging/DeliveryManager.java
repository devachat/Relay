package com.relay.messaging;

import com.relay.database.repositories.MessageRepository;
import com.relay.mesh.MeshManager;
import com.relay.models.Message;
import com.relay.models.Packet;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Handles delivery acknowledgements (ACKs) and periodic store-and-forward retries.
 */
public class DeliveryManager {

    public interface RetryHandler {
        void onRetryMessage(Message message);
    }

    private final String localUserId;
    private final MeshManager meshManager;
    private final MessageQueue messageQueue;
    private final MessageRepository messageRepository; // Nullable in pure JVM unit tests
    private ScheduledFuture<?> retryTask;

    public DeliveryManager(String localUserId,
                           MeshManager meshManager,
                           MessageQueue messageQueue,
                           MessageRepository messageRepository) {
        this.localUserId = localUserId;
        this.meshManager = meshManager;
        this.messageQueue = messageQueue;
        this.messageRepository = messageRepository;
    }

    public void startRetryLoop(RetryHandler retryHandler) {
        if (retryTask != null && !retryTask.isCancelled()) {
            return;
        }
        retryTask = ThreadManager.scheduled().scheduleWithFixedDelay(() -> {
            for (Message msg : messageQueue.snapshot()) {
                if (msg.getRetryCount() >= Constants.MAX_MESSAGE_RETRIES) {
                    messageQueue.remove(msg.getMessageId());
                    if (messageRepository != null) {
                        messageRepository.updateStatusSync(msg.getMessageId(), Message.STATUS_FAILED);
                    }
                    continue;
                }
                msg.setRetryCount(msg.getRetryCount() + 1);
                if (messageRepository != null) {
                    messageRepository.incrementRetryCountSync(msg.getMessageId());
                }
                retryHandler.onRetryMessage(msg);
            }
        }, Constants.RETRY_INTERVAL_MS, Constants.RETRY_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public void stopRetryLoop() {
        if (retryTask != null) {
            retryTask.cancel(false);
            retryTask = null;
        }
    }

    public void sendAck(String recipientId, String messageId) {
        Packet ack = new Packet(
                localUserId,
                recipientId,
                Packet.Type.ACK,
                Constants.DEFAULT_PACKET_TTL,
                messageId
        );
        meshManager.sendPacket(ack);
    }

    public void handleAck(Packet ackPacket) {
        String messageId = ackPacket.getPayload();
        if (messageId == null || messageId.isEmpty()) {
            return;
        }
        messageQueue.remove(messageId);
        if (messageRepository != null) {
            messageRepository.updateStatus(messageId, Message.STATUS_DELIVERED);
        }
    }
}
