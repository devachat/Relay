package com.relay.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.relay.models.Message;

import java.util.List;

@Dao
public interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Message message);

    @Update
    void update(Message message);

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY timestamp ASC")
    List<Message> getMessagesForChat(String chatId);

    @Query("SELECT * FROM messages WHERE messageId = :messageId LIMIT 1")
    Message getMessageById(String messageId);

    @Query("SELECT * FROM messages WHERE isOutgoing = 1 AND status = :status AND retryCount < :maxRetries ORDER BY timestamp ASC")
    List<Message> getPendingOutgoingMessages(int status, int maxRetries);

    @Query("UPDATE messages SET status = :status WHERE messageId = :messageId")
    void updateStatus(String messageId, int status);

    @Query("UPDATE messages SET retryCount = retryCount + 1 WHERE messageId = :messageId")
    void incrementRetryCount(String messageId);

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    void deleteByChatId(String chatId);
}
