package com.relay.database.repositories;

import com.relay.database.RelayDatabase;
import com.relay.database.dao.MessageDao;
import com.relay.models.Message;
import com.relay.utils.Constants;
import com.relay.utils.ThreadManager;

import java.util.List;
import java.util.function.Consumer;

/**
 * Repository wrapping MessageDao operations on background I/O threads.
 */
public class MessageRepository {

    private final MessageDao messageDao;

    public MessageRepository(RelayDatabase database) {
        this.messageDao = database.messageDao();
    }

    public void insertMessage(Message message) {
        ThreadManager.io().execute(() -> messageDao.insert(message));
    }

    public void insertMessageSync(Message message) {
        messageDao.insert(message);
    }

    public void getMessagesForChat(String chatId, Consumer<List<Message>> callback) {
        ThreadManager.io().execute(() -> {
            List<Message> messages = messageDao.getMessagesForChat(chatId);
            ThreadManager.runOnMain(() -> callback.accept(messages));
        });
    }

    public List<Message> getPendingOutgoingMessagesSync() {
        return messageDao.getPendingOutgoingMessages(Message.STATUS_PENDING, Constants.MAX_MESSAGE_RETRIES);
    }

    public void updateStatus(String messageId, int status) {
        ThreadManager.io().execute(() -> messageDao.updateStatus(messageId, status));
    }

    public void updateStatusSync(String messageId, int status) {
        messageDao.updateStatus(messageId, status);
    }

    public void incrementRetryCountSync(String messageId) {
        messageDao.incrementRetryCount(messageId);
    }

    public Message getMessageByIdSync(String messageId) {
        return messageDao.getMessageById(messageId);
    }
}
