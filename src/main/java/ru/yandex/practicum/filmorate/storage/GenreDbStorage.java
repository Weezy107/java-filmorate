package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.storage.mapper.GenreRowMapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class GenreDbStorage implements GenreStorage {
    private final JdbcTemplate jdbc;
    private final GenreRowMapper genreRowMapper;

    @Override
    public List<Genre> findAll() {
        String sql = "SELECT genre_id, name FROM genres ORDER BY genre_id";
        return jdbc.query(sql, genreRowMapper);
    }

    @Override
    public Optional<Genre> findById(Long id) {
        if (id == null) {
            throw new ValidationException("Id жанра должен быть указан");
        }
        String sql = "SELECT genre_id, name FROM genres WHERE genre_id = ?";
        List<Genre> results = jdbc.query(sql, genreRowMapper, id);
        return results.stream().findFirst();
    }

    @Override
    public List<Genre> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT genre_id, name FROM genres WHERE genre_id IN (" + placeholders + ") ORDER BY genre_id";
        return jdbc.query(sql, genreRowMapper, ids.toArray());
    }
}
