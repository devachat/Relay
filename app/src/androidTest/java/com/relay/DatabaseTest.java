package com.relay;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.relay.database.RelayDatabase;
import com.relay.database.dao.ChatDao;
import com.relay.database.dao.MessageDao;
import com.relay.database.dao.UserDao;
import com.relay.models.Chat;
import com.relay.models.Message;
import com.relay.models.User;
import com.relay.utils.Constants;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class DatabaseTest {

    private RelayDatabase db;
    private UserDao userDao;
    private ChatDao chatDao;
    private MessageDao messageDao;

    @Before
    public void createDb() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, RelayDatabase.class).build();
        userDao = db.userDao();
        chatDao = db.chatDao();
        messageDao = db.messageDao();
    }

    @After
    public void closeDb() {
        db.close();
    }

    @Test
    public void testInsertUpdateAndQueryUserChatMessages() {
        User peer = new User("peer_1", "Bob", "ed25519_pub", "mlkem_pub");
        userDao.insert(peer);
        userDao.setVerified("peer_1", true);
        User loadedUser = userDao.getUserById("peer_1");
        assertNotNull(loadedUser);
        assertTrue(loadedUser.isVerified());

        Chat chat = new Chat("chat_peer_1", "peer_1", "Bob");
        chat.setUnreadCount(3);
        chatDao.insert(chat);
        chatDao.clearUnreadCount("chat_peer_1");
        assertEquals(0, chatDao.getChatByPeerId("peer_1").getUnreadCount());

        Message msg = new Message("m1", "chat_peer_1", "me", "peer_1", "Hi Bob", 12345L, Message.STATUS_PENDING, true);
        messageDao.insert(msg);

        List<Message> pending = messageDao.getPendingOutgoingMessages(Message.STATUS_PENDING, Constants.MAX_MESSAGE_RETRIES);
        assertEquals(1, pending.size());

        messageDao.incrementRetryCount("m1");
        messageDao.updateStatus("m1", Message.STATUS_DELIVERED);
        Message updated = messageDao.getMessageById("m1");
        assertEquals(1, updated.getRetryCount());
        assertEquals(Message.STATUS_DELIVERED, updated.getStatus());
    }
}
