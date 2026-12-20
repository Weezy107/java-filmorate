package ru.yandex.practicum.filmorate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.UserStorage;

import java.util.Collection;
import java.util.List;

@Slf4j
@Service
public class UserService {
    private final UserStorage userStorage;

    @Autowired
    public UserService(@Qualifier("userDbStorage") UserStorage userStorage) {
        this.userStorage = userStorage;
    }

    public Collection<User> findAll() {
        return userStorage.findAll();
    }

    public User findById(Long id) {
        return userStorage.findById(id)
                .orElseThrow(() -> {
                    log.warn("Пользователь с id = {} не найден", id);
                    return new NotFoundException("Пользователь с id = " + id + " не найден");
                });
    }

    public User create(User user) {
        validate(user);
        return userStorage.create(user);
    }

    public User update(User user) {
        validate(user);
        return userStorage.update(user);
    }

    public void addFriend(Long userId, Long friendId) {
        verifyUserExists(userId);
        verifyUserExists(friendId);
        if (userId.equals(friendId)) {
            log.warn("Ошибка добавления в друзья: пользователь с id = {} пытается добавить сам себя", userId);
            throw new ValidationException("Пользователь не может добавить сам себя в друзья");
        }
        userStorage.addFriend(userId, friendId);
        log.info("Пользователь с id = {} добавил в друзья пользователя с id = {}", userId, friendId);
    }

    public void removeFriend(Long userId, Long friendId) {
        verifyUserExists(userId);
        verifyUserExists(friendId);
        userStorage.removeFriend(userId, friendId);
        log.info("Пользователь с id = {} удалил из друзей пользователя с id = {}", userId, friendId);
    }

    public List<User> getFriends(Long userId) {
        verifyUserExists(userId);
        log.debug("Запрос списка друзей пользователя с id = {}", userId);
        return userStorage.findFriends(userId);
    }

    public List<User> getCommonFriends(Long userId, Long otherId) {
        verifyUserExists(userId);
        verifyUserExists(otherId);
        log.debug("Запрос общих друзей пользователей с id = {} и id = {}", userId, otherId);
        return userStorage.findCommonFriends(userId, otherId);
    }

    private void verifyUserExists(Long id) {
        if (id == null) {
            log.warn("Ошибка проверки пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        if (!userStorage.existsById(id)) {
            log.warn("Пользователь с id = {} не найден", id);
            throw new NotFoundException("Пользователь с id = " + id + " не найден");
        }
    }

    private void validate(User user) {
        if (user == null) {
            log.warn("Ошибка валидации пользователя: передан пустой запрос");
            throw new ValidationException("Пользователь не может быть null");
        }
        if (user.getLogin() == null || user.getLogin().isBlank() || user.getLogin().contains(" ")) {
            log.warn("Ошибка валидации пользователя: некорректный логин '{}'", user.getLogin());
            throw new ValidationException("Логин не может быть пустым и содержать пробелы");
        }
        if (user.getName() == null || user.getName().isBlank()) {
            user.setName(user.getLogin());
            log.debug("Имя пользователя не задано, использован логин: {}", user.getLogin());
        }
    }
}
