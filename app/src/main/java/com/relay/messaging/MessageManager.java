package com.relay.messaging;

import com.relay.crypto.CryptoManager;
import com.relay.database.repositories.ChatRepository;
import com.relay.database.repositories.MessageRepository;
import com.relay.database.repositories.UserRepository;
import com.relay.mesh.MeshManager;
import com.relay.models.Chat;
import com.relay.models.Message;
import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.models.User;
import com.relay.utils.Constants;
import com.relay.utils.JsonUtils;
import com.relay.utils.ThreadManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates end-to-end encrypted messaging, authenticated ML-KEM handshakes,
 * local persistence, store-and-forward queuing, and delivery acknowledgements.
 */
public class MessageManager implements MeshManager.MeshListener {

    public interface MessageListener {
        void onMessageReceived(Message message);

        void onMessageStatusUpdated(String messageId, int status);

        void onPeerSessionEstablished(String peerId);
    }

    public static class HandshakePayload {
        public String userId;
        public String displayName;
        public String identityPublicKey;
        public String kemPublicKey;
    }

    public static class DataPayload {
        public String messageId;
        public String ciphertext;
        public long timestamp;
    }

    private final CryptoManager cryptoManager;
    private final MeshManager meshManager;
    private final MessageRepository messageRepository;
    private final ChatRepository chatRepository;
    private final UserRepository userRepository;
    private final MessageQueue messageQueue;
    private final DeliveryManager deliveryManager;
    private final List<MessageListener> listeners = new ArrayList<>();

    public MessageManager(CryptoManager cryptoManager,
                          MeshManager meshManager,
                          MessageRepository messageRepository,
                          ChatRepository chatRepository,
                          UserRepository userRepository) {
        this.cryptoManager = cryptoManager;
        this.meshManager = meshManager;
        this.messageRepository = messageRepository;
        this.chatRepository = chatRepository;
        this.userRepository = userRepository;
        this.messageQueue = new MessageQueue();
        this.deliveryManager = new DeliveryManager(
                cryptoManager.getIdentityManager().getLocalUserId(),
                meshManager,
                messageQueue,
                messageRepository
        );
        this.meshManager.addListener(this);
    }

    public void start() {
        deliveryManager.startRetryLoop(this::transmitMessage);
    }

    public void stop() {
        deliveryManager.stopRetryLoop();
    }

    public void addListener(MessageListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(MessageListener listener) {
        listeners.remove(listener);
    }

    /**
     * Sends an authenticated handshake packet advertising our Ed25519 identity and ML-KEM public key.
     */
    public void sendHandshake(String targetPeerId) {
        try {
            HandshakePayload payload = new HandshakePayload();
            payload.userId = cryptoManager.getIdentityManager().getLocalUserId();
            payload.displayName = cryptoManager.getIdentityManager().getDisplayName();
            payload.identityPublicKey = cryptoManager.getIdentityManager().getPublicKeyBase64();
            payload.kemPublicKey = cryptoManager.getLocalKemPublicKeyBase64();

            String json = JsonUtils.toJson(payload);
            Packet packet = new Packet(
                    payload.userId,
                    "*",
                    Packet.Type.HANDSHAKE,
                    Constants.DEFAULT_PACKET_TTL,
                    json
            );
            packet.setSignature(cryptoManager.getIdentityManager().sign(json));
            meshManager.sendPacket(packet);
        } catch (Exception ignored) {
        }
    }

    /**
     * Encrypts, persists, and routes a chat message to the destination peer.
     */
    public Message sendMessage(String recipientId, String plaintext) throws Exception {
        String localUserId = cryptoManager.getIdentityManager().getLocalUserId();
        String messageId = UUID.randomUUID().toString();
        String chatId = "chat_" + recipientId;
        long now = System.currentTimeMillis();

        Message message = new Message(
                messageId,
                chatId,
                localUserId,
                recipientId,
                plaintext,
                now,
                Message.STATUS_PENDING,
                true
        );

        if (messageRepository != null) {
            messageRepository.insertMessage(message);
        }
        if (chatRepository != null) {
            ThreadManager.io().execute(() -> {
                String peerName = resolvePeerName(recipientId);
                Chat chat = chatRepository.getOrCreateChatSync(recipientId, peerName);
                chat.setPeerName(peerName);
                chat.setLastMessagePreview(plaintext);
                chat.setLastMessageTimestamp(now);
                chatRepository.updateChatSync(chat);
            });
        }

        messageQueue.enqueue(message);
        transmitMessage(message);
        return message;
    }

    /**
     * Resends a failed or pending message by resetting its retry count and re-queuing it.
     */
    public void resendMessage(Message message) {
        if (message == null || !message.isOutgoing()) {
            return;
        }
        message.setRetryCount(0);
        message.setStatus(Message.STATUS_PENDING);
        if (messageRepository != null) {
            messageRepository.updateStatus(message.getMessageId(), Message.STATUS_PENDING);
        }
        notifyStatusUpdated(message.getMessageId(), Message.STATUS_PENDING);
        messageQueue.enqueue(message);
        transmitMessage(message);
    }

    private void transmitMessage(Message message) {
        if (!cryptoManager.hasSessionWith(message.getRecipientId())) {
            return; // Keep in MessageQueue until ML-KEM session key is established
        }
        try {
            DataPayload dataPayload = new DataPayload();
            dataPayload.messageId = message.getMessageId();
            dataPayload.ciphertext = cryptoManager.encryptForPeer(message.getRecipientId(), message.getContent());
            dataPayload.timestamp = message.getTimestamp();

            String json = JsonUtils.toJson(dataPayload);
            Packet packet = new Packet(
                    message.getSenderId(),
                    message.getRecipientId(),
                    Packet.Type.DATA,
                    Constants.DEFAULT_PACKET_TTL,
                    json
            );
            packet.setSignature(cryptoManager.getIdentityManager().sign(json));

            if (meshManager.sendPacket(packet)) {
                message.setStatus(Message.STATUS_SENT);
                if (messageRepository != null) {
                    messageRepository.updateStatus(message.getMessageId(), Message.STATUS_SENT);
                }
                notifyStatusUpdated(message.getMessageId(), Message.STATUS_SENT);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onPacketForLocalDevice(String fromPeerId, Packet packet) {
        if (packet == null || packet.getType() == null) {
            return;
        }
        switch (packet.getType()) {
            case HANDSHAKE:
                handleHandshake(packet);
                break;
            case KEY_EXCHANGE:
                handleKeyExchange(packet);
                break;
            case DATA:
                handleDataPacket(packet);
                break;
            case ACK:
                deliveryManager.handleAck(packet);
                notifyStatusUpdated(packet.getPayload(), Message.STATUS_DELIVERED);
                break;
        }
    }

    private void handleHandshake(Packet packet) {
        try {
            HandshakePayload payload = JsonUtils.fromJson(packet.getPayload(), HandshakePayload.class);
            if (payload == null || payload.identityPublicKey == null) {
                return;
            }
            boolean valid = cryptoManager.getIdentityManager().verify(
                    packet.getPayload(),
                    packet.getSignature(),
                    payload.identityPublicKey
            );
            if (!valid) {
                return;
            }
            String localId = cryptoManager.getIdentityManager().getLocalUserId();
            if (localId.equals(payload.userId)) {
                return;
            }
            if (userRepository != null) {
                User user = new User(payload.userId, payload.displayName, payload.identityPublicKey, payload.kemPublicKey);
                userRepository.saveUserSync(user);
            }
            if (chatRepository != null && payload.displayName != null && !payload.displayName.isEmpty()) {
                ThreadManager.io().execute(() -> {
                    Chat existing = chatRepository.getOrCreateChatSync(payload.userId, payload.displayName);
                    existing.setPeerName(payload.displayName);
                    chatRepository.updateChatSync(existing);
                });
            }
            notifySessionEstablished(payload.userId);
            // Deterministic initiator election so only one side encapsulates
            if (localId.compareTo(payload.userId) < 0 && !cryptoManager.hasSessionWith(payload.userId)) {
                String encapsulation = cryptoManager.initiateKeyExchange(payload.userId, payload.kemPublicKey);
                Packet kxPacket = new Packet(
                        localId,
                        payload.userId,
                        Packet.Type.KEY_EXCHANGE,
                        Constants.DEFAULT_PACKET_TTL,
                        encapsulation
                );
                kxPacket.setSignature(cryptoManager.getIdentityManager().sign(encapsulation));
                meshManager.sendPacket(kxPacket);
                flushPendingForPeer(payload.userId);
            }
        } catch (Exception ignored) {
        }
    }

    private void handleKeyExchange(Packet packet) {
        try {
            if (userRepository != null) {
                User sender = userRepository.getUserByIdSync(packet.getSourceId());
                if (sender != null && sender.getIdentityPublicKey() != null && packet.getSignature() != null) {
                    boolean valid = cryptoManager.getIdentityManager().verify(
                            packet.getPayload(),
                            packet.getSignature(),
                            sender.getIdentityPublicKey()
                    );
                    if (!valid) {
                        return;
                    }
                }
            }
            cryptoManager.completeKeyExchange(packet.getSourceId(), packet.getPayload());
            notifySessionEstablished(packet.getSourceId());
            flushPendingForPeer(packet.getSourceId());
        } catch (Exception ignored) {
        }
    }

    private void handleDataPacket(Packet packet) {
        try {
            DataPayload dataPayload = JsonUtils.fromJson(packet.getPayload(), DataPayload.class);
            if (dataPayload == null || dataPayload.ciphertext == null) {
                return;
            }
            String plaintext = cryptoManager.decryptFromPeer(packet.getSourceId(), dataPayload.ciphertext);
            String localUserId = cryptoManager.getIdentityManager().getLocalUserId();
            String chatId = "chat_" + packet.getSourceId();

            Message message = new Message(
                    dataPayload.messageId,
                    chatId,
                    packet.getSourceId(),
                    localUserId,
                    plaintext,
                    dataPayload.timestamp,
                    Message.STATUS_DELIVERED,
                    false
            );

            if (messageRepository != null) {
                messageRepository.insertMessage(message);
            }
            if (chatRepository != null) {
                ThreadManager.io().execute(() -> {
                    String peerName = resolvePeerName(packet.getSourceId());
                    Chat chat = chatRepository.getOrCreateChatSync(packet.getSourceId(), peerName);
                    chat.setPeerName(peerName);
                    chat.setLastMessagePreview(plaintext);
                    chat.setLastMessageTimestamp(dataPayload.timestamp);
                    chat.setUnreadCount(chat.getUnreadCount() + 1);
                    chatRepository.updateChatSync(chat);
                });
            }

            deliveryManager.sendAck(packet.getSourceId(), dataPayload.messageId);
            for (MessageListener listener : listeners) {
                listener.onMessageReceived(message);
            }
        } catch (Exception ignored) {
        }
    }

    private String resolvePeerName(String peerId) {
        if (userRepository != null) {
            User user = userRepository.getUserByIdSync(peerId);
            if (user != null && user.getDisplayName() != null && !user.getDisplayName().isEmpty()) {
                return user.getDisplayName();
            }
        }
        return peerId;
    }

    private void flushPendingForPeer(String peerId) {
        for (Message msg : messageQueue.snapshot()) {
            if (peerId.equals(msg.getRecipientId())) {
                transmitMessage(msg);
            }
        }
    }

    private void notifyStatusUpdated(String messageId, int status) {
        for (MessageListener listener : listeners) {
            listener.onMessageStatusUpdated(messageId, status);
        }
    }

    private void notifySessionEstablished(String peerId) {
        for (MessageListener listener : listeners) {
            listener.onPeerSessionEstablished(peerId);
        }
    }

    @Override
    public void onPeerConnected(Peer peer) {
        sendHandshake(peer.getPeerId());
    }

    @Override
    public void onPeerDisconnected(String peerId) {
    }
}
