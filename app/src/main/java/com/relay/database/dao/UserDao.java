package com.relay.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.relay.models.User;

import java.util.List;

@Dao
public interface UserDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(User user);

    @Update
    void update(User user);

    @Query("SELECT * FROM users ORDER BY displayName ASC")
    List<User> getAllUsers();

    @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
    User getUserById(String userId);

    @Query("UPDATE users SET verified = :verified WHERE userId = :userId")
    void setVerified(String userId, boolean verified);

    @Query("DELETE FROM users WHERE userId = :userId")
    void deleteById(String userId);
}
