package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.Mpa;
import ru.yandex.practicum.filmorate.storage.mapper.MpaRowMapper;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MpaDbStorage implements MpaStorage {
    private final JdbcTemplate jdbc;
    private final MpaRowMapper mpaRowMapper;

    @Override
    public List<Mpa> findAll() {
        String sql = "SELECT mpa_id, name FROM mpa_ratings ORDER BY mpa_id";
        return jdbc.query(sql, mpaRowMapper);
    }

    @Override
    public Optional<Mpa> findById(Long id) {
        if (id == null) {
            throw new ValidationException("Id рейтинга MPA должен быть указан");
        }
        String sql = "SELECT mpa_id, name FROM mpa_ratings WHERE mpa_id = ?";
        List<Mpa> results = jdbc.query(sql, mpaRowMapper, id);
        return results.stream().findFirst();
    }

    @Override
    public boolean existsById(Long id) {
        if (id == null) {
            return false;
        }
        String sql = "SELECT 1 FROM mpa_ratings WHERE mpa_id = ? LIMIT 1";
        Integer result = jdbc.query(sql, (rs, rowNum) -> 1, id)
                .stream()
                .findFirst()
                .orElse(null);
        return result != null;
    }
}
