package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.mapper.UserRowMapper;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Repository("userDbStorage")
@RequiredArgsConstructor
public class UserDbStorage implements UserStorage {
    private final JdbcTemplate jdbc;
    private final UserRowMapper userRowMapper;

    @Override
    public Collection<User> findAll() {
        String sql = "SELECT user_id, email, login, name, birthday FROM users ORDER BY user_id";
        List<User> users = jdbc.query(sql, userRowMapper);
        enrichFriends(users);
        return users;
    }

    @Override
    public Optional<User> findById(Long id) {
        if (id == null) {
            log.warn("Ошибка поиска пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        String sql = "SELECT user_id, email, login, name, birthday FROM users WHERE user_id = ?";
        List<User> users = jdbc.query(sql, userRowMapper, id);
        enrichFriends(users);
        return users.stream().findFirst();
    }

    @Override
    public boolean existsById(Long id) {
        if (id == null) {
            return false;
        }
        String sql = "SELECT 1 FROM users WHERE user_id = ? LIMIT 1";
        Integer result = jdbc.query(sql, (rs, rowNum) -> 1, id)
                .stream()
                .findFirst()
                .orElse(null);
        return result != null;
    }

    @Override
    public User create(User user) {
        if (user == null) {
            log.warn("Ошибка создания пользователя: передан пустой запрос");
            throw new ValidationException("Пользователь не может быть null");
        }
        String sql = "INSERT INTO users (email, login, name, birthday) VALUES (?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, user.getEmail());
            ps.setString(2, user.getLogin());
            ps.setString(3, user.getName());
            ps.setDate(4, Date.valueOf(user.getBirthday()));
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Не удалось сохранить пользователя: не получен сгенерированный id");
        }
        user.setId(key.longValue());
        if (user.getFriends() == null) {
            user.setFriends(new HashMap<>());
        }
        log.info("Добавлен новый пользователь в БД: {}", user);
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
        String sql = "UPDATE users SET email = ?, login = ?, name = ?, birthday = ? WHERE user_id = ?";
        int updated = jdbc.update(sql,
                user.getEmail(),
                user.getLogin(),
                user.getName(),
                Date.valueOf(user.getBirthday()),
                user.getId());
        if (updated == 0) {
            log.warn("Ошибка обновления пользователя: пользователь с id = {} не найден", user.getId());
            throw new NotFoundException("Пользователь с id = " + user.getId() + " не найден");
        }
        log.info("Обновлён пользователь в БД: {}", user);
        return findById(user.getId()).orElseThrow(() ->
                new NotFoundException("Пользователь с id = " + user.getId() + " не найден"));
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            log.warn("Ошибка удаления пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        int deleted = jdbc.update("DELETE FROM users WHERE user_id = ?", id);
        if (deleted == 0) {
            log.warn("Ошибка удаления пользователя: пользователь с id = {} не найден", id);
            throw new NotFoundException("Пользователь с id = " + id + " не найден");
        }
        log.info("Удалён пользователь из БД с id = {}", id);
    }

    @Override
    public void addFriend(Long userId, Long friendId) {
        String checkReverseSql = "SELECT COUNT(*) FROM friendships WHERE user_id = ? AND friend_id = ?";
        Integer reverseCount = jdbc.queryForObject(checkReverseSql, Integer.class, friendId, userId);
        boolean isMutual = reverseCount != null && reverseCount > 0;
        String statusName = isMutual ? FriendshipStatus.CONFIRMED.name() : FriendshipStatus.UNCONFIRMED.name();

        String mergeSql = "MERGE INTO friendships (user_id, friend_id, status_id) KEY (user_id, friend_id) "
                + "VALUES (?, ?, (SELECT status_id FROM friendship_statuses WHERE name = ?))";
        jdbc.update(mergeSql, userId, friendId, statusName);

        if (isMutual) {
            String updateReverseSql = "UPDATE friendships "
                    + "SET status_id = (SELECT status_id FROM friendship_statuses WHERE name = ?) "
                    + "WHERE user_id = ? AND friend_id = ?";
            jdbc.update(updateReverseSql, FriendshipStatus.CONFIRMED.name(), friendId, userId);
        }
    }

    @Override
    public void removeFriend(Long userId, Long friendId) {
        jdbc.update("DELETE FROM friendships WHERE user_id = ? AND friend_id = ?", userId, friendId);
        String downgradeReverseSql = "UPDATE friendships "
                + "SET status_id = (SELECT status_id FROM friendship_statuses WHERE name = ?) "
                + "WHERE user_id = ? AND friend_id = ?";
        jdbc.update(downgradeReverseSql, FriendshipStatus.UNCONFIRMED.name(), friendId, userId);
    }

    @Override
    public List<User> findFriends(Long userId) {
        String sql = "SELECT u.user_id, u.email, u.login, u.name, u.birthday "
                + "FROM friendships f "
                + "JOIN users u ON f.friend_id = u.user_id "
                + "WHERE f.user_id = ? "
                + "ORDER BY u.user_id";
        List<User> friends = jdbc.query(sql, userRowMapper, userId);
        enrichFriends(friends);
        return friends;
    }

    @Override
    public List<User> findCommonFriends(Long userId, Long otherId) {
        String sql = "SELECT u.user_id, u.email, u.login, u.name, u.birthday "
                + "FROM friendships f1 "
                + "JOIN friendships f2 ON f1.friend_id = f2.friend_id "
                + "JOIN users u ON f1.friend_id = u.user_id "
                + "WHERE f1.user_id = ? AND f2.user_id = ? "
                + "ORDER BY u.user_id";
        List<User> common = jdbc.query(sql, userRowMapper, userId, otherId);
        enrichFriends(common);
        return common;
    }

    private void enrichFriends(List<User> users) {
        if (users.isEmpty()) {
            return;
        }
        Map<Long, User> userById = users.stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        String placeholders = String.join(",", Collections.nCopies(userById.size(), "?"));
        String sql = "SELECT f.user_id, f.friend_id, fs.name AS status_name "
                + "FROM friendships f "
                + "JOIN friendship_statuses fs ON f.status_id = fs.status_id "
                + "WHERE f.user_id IN (" + placeholders + ")";
        Object[] params = userById.keySet().toArray();
        jdbc.query(sql, rs -> {
            Long uid = rs.getLong("user_id");
            Long fid = rs.getLong("friend_id");
            FriendshipStatus status = FriendshipStatus.valueOf(rs.getString("status_name"));
            User u = userById.get(uid);
            if (u != null) {
                u.getFriends().put(fid, status);
            }
        }, params);
    }
}
