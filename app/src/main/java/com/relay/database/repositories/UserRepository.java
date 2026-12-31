package com.relay.database.repositories;

import com.relay.database.RelayDatabase;
import com.relay.database.dao.UserDao;
import com.relay.models.User;
import com.relay.utils.ThreadManager;

import java.util.List;
import java.util.function.Consumer;

/**
 * Repository wrapping UserDao operations.
 */
public class UserRepository {

    private final UserDao userDao;

    public UserRepository(RelayDatabase database) {
        this.userDao = database.userDao();
    }

    public void saveUser(User user) {
        ThreadManager.io().execute(() -> userDao.insert(user));
    }

    public void saveUserSync(User user) {
        userDao.insert(user);
    }

    public User getUserByIdSync(String userId) {
        return userDao.getUserById(userId);
    }

    public void getAllUsers(Consumer<List<User>> callback) {
        ThreadManager.io().execute(() -> {
            List<User> users = userDao.getAllUsers();
            ThreadManager.runOnMain(() -> callback.accept(users));
        });
    }

    public void setVerified(String userId, boolean verified) {
        ThreadManager.io().execute(() -> userDao.setVerified(userId, verified));
    }
}
