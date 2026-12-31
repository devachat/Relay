package com.relay.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.relay.models.Chat;

import java.util.List;

@Dao
public interface ChatDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Chat chat);

    @Update
    void update(Chat chat);

    @Query("SELECT * FROM chats ORDER BY lastMessageTimestamp DESC")
    List<Chat> getAllChats();

    @Query("SELECT * FROM chats WHERE chatId = :chatId LIMIT 1")
    Chat getChatById(String chatId);

    @Query("SELECT * FROM chats WHERE peerId = :peerId LIMIT 1")
    Chat getChatByPeerId(String peerId);

    @Query("UPDATE chats SET unreadCount = 0 WHERE chatId = :chatId")
    void clearUnreadCount(String chatId);

    @Query("DELETE FROM chats WHERE chatId = :chatId")
    void deleteById(String chatId);
}
