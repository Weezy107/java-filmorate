package ru.yandex.practicum.filmorate.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component("inMemoryUserStorage")
public class InMemoryUserStorage implements UserStorage {
    private final Map<Long, User> users = new HashMap<>();
    private long nextId = 1;

    @Override
    public Collection<User> findAll() {
        log.debug("Запрос списка всех пользователей. Текущее количество: {}", users.size());
        return new ArrayList<>(users.values());
    }

    @Override
    public Optional<User> findById(Long id) {
        if (id == null) {
            log.warn("Ошибка поиска пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public boolean existsById(Long id) {
        return id != null && users.containsKey(id);
    }

    @Override
    public User create(User user) {
        if (user == null) {
            log.warn("Ошибка создания пользователя: передан пустой запрос");
            throw new ValidationException("Пользователь не может быть null");
        }
        if (user.getFriends() == null) {
            user.setFriends(new HashMap<>());
        }
        user.setId(nextId++);
        users.put(user.getId(), user);
        log.info("Добавлен новый пользователь: {}", user);
        return user;
    }

    @Override
    public User update(User user) {
        if (user == null) {
            log.warn("Ошибка обновления пользователя: передан пустой запрос");
            throw new ValidationException("Пользователь не может быть null");
        }
        if (user.getId() == null) {
            log.warn("Ошибка обновления пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        User existing = users.get(user.getId());
        if (existing == null) {
            log.warn("Ошибка обновления пользователя: пользователь с id = {} не найден", user.getId());
            throw new NotFoundException("Пользователь с id = " + user.getId() + " не найден");
        }
        if (user.getFriends() == null) {
            user.setFriends(new HashMap<>(existing.getFriends()));
        } else if (user.getFriends().isEmpty() && !existing.getFriends().isEmpty()) {
            user.setFriends(new HashMap<>(existing.getFriends()));
        }
        users.put(user.getId(), user);
        log.info("Обновлён пользователь: {}", user);
        return user;
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            log.warn("Ошибка удаления пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        if (!users.containsKey(id)) {
            log.warn("Ошибка удаления пользователя: пользователь с id = {} не найден", id);
            throw new NotFoundException("Пользователь с id = " + id + " не найден");
        }
        users.remove(id);
        for (User u : users.values()) {
            u.getFriends().remove(id);
        }
        log.info("Был удалён пользователь с id = {}", id);
    }

    @Override
    public void addFriend(Long userId, Long friendId) {
        User user = getExisting(userId);
        User friend = getExisting(friendId);
        if (friend.getFriends().containsKey(userId)) {
            user.getFriends().put(friendId, FriendshipStatus.CONFIRMED);
            friend.getFriends().put(userId, FriendshipStatus.CONFIRMED);
        } else {
            user.getFriends().put(friendId, FriendshipStatus.UNCONFIRMED);
        }
    }

    @Override
    public void removeFriend(Long userId, Long friendId) {
        User user = getExisting(userId);
        User friend = getExisting(friendId);
        user.getFriends().remove(friendId);
        if (friend.getFriends().containsKey(userId)) {
            friend.getFriends().put(userId, FriendshipStatus.UNCONFIRMED);
        }
    }

    @Override
    public List<User> findFriends(Long userId) {
        User user = getExisting(userId);
        return user.getFriends().keySet().stream()
                .map(users::get)
                .filter(u -> u != null)
                .toList();
    }

    @Override
    public List<User> findCommonFriends(Long userId, Long otherId) {
        User user = getExisting(userId);
        User other = getExisting(otherId);
        Set<Long> otherFriends = other.getFriends().keySet();
        return user.getFriends().keySet().stream()
                .filter(otherFriends::contains)
                .map(users::get)
                .filter(u -> u != null)
                .toList();
    }

    private User getExisting(Long id) {
        return findById(id).orElseThrow(() ->
                new NotFoundException("Пользователь с id = " + id + " не найден"));
    }
}
