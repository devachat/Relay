package com.relay.database.repositories;

import com.relay.database.RelayDatabase;
import com.relay.database.dao.ChatDao;
import com.relay.models.Chat;
import com.relay.utils.ThreadManager;

import java.util.List;
import java.util.function.Consumer;

/**
 * Repository wrapping ChatDao operations.
 */
public class ChatRepository {

    private final ChatDao chatDao;

    public ChatRepository(RelayDatabase database) {
        this.chatDao = database.chatDao();
    }

    public void getAllChats(Consumer<List<Chat>> callback) {
        ThreadManager.io().execute(() -> {
            List<Chat> chats = chatDao.getAllChats();
            ThreadManager.runOnMain(() -> callback.accept(chats));
        });
    }

    public Chat getOrCreateChatSync(String peerId, String peerName) {
        Chat existing = chatDao.getChatByPeerId(peerId);
        if (existing != null) {
            return existing;
        }
        Chat created = new Chat("chat_" + peerId, peerId, peerName);
        chatDao.insert(created);
        return created;
    }

    public void updateChatSync(Chat chat) {
        chatDao.insert(chat);
    }

    public void clearUnreadCount(String chatId) {
        ThreadManager.io().execute(() -> chatDao.clearUnreadCount(chatId));
    }
}
