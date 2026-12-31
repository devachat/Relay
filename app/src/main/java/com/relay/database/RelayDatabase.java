package com.relay.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.relay.database.dao.ChatDao;
import com.relay.database.dao.MessageDao;
import com.relay.database.dao.UserDao;
import com.relay.models.Chat;
import com.relay.models.Message;
import com.relay.models.User;

/**
 * Room SQLite database for offline persistent storage of users, chats, and messages.
 */
@Database(entities = {User.class, Chat.class, Message.class}, version = 1, exportSchema = true)
public abstract class RelayDatabase extends RoomDatabase {

    private static volatile RelayDatabase instance;

    public abstract UserDao userDao();

    public abstract ChatDao chatDao();

    public abstract MessageDao messageDao();

    public static RelayDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (RelayDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    RelayDatabase.class,
                                    "relay_database"
                            )
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return instance;
    }
}
