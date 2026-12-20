package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.storage.mapper.FilmRowMapper;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Repository("filmDbStorage")
@RequiredArgsConstructor
public class FilmDbStorage implements FilmStorage {
    private static final String BASE_SELECT =
            "SELECT f.film_id, f.name, f.description, f.release_date, f.duration, "
                    + "f.mpa_id, m.name AS mpa_name "
                    + "FROM films f "
                    + "LEFT JOIN mpa_ratings m ON f.mpa_id = m.mpa_id";

    private final JdbcTemplate jdbc;
    private final FilmRowMapper filmRowMapper;

    @Override
    public Collection<Film> findAll() {
        String sql = BASE_SELECT + " ORDER BY f.film_id";
        List<Film> films = jdbc.query(sql, filmRowMapper);
        enrichFilms(films);
        return films;
    }

    @Override
    public Optional<Film> findById(Long id) {
        if (id == null) {
            log.warn("Ошибка поиска фильма: не указан id");
            throw new ValidationException("Id фильма должен быть указан");
        }
        String sql = BASE_SELECT + " WHERE f.film_id = ?";
        List<Film> films = jdbc.query(sql, filmRowMapper, id);
        enrichFilms(films);
        return films.stream().findFirst();
    }

    @Override
    public boolean existsById(Long id) {
        if (id == null) {
            return false;
        }
        String sql = "SELECT 1 FROM films WHERE film_id = ? LIMIT 1";
        Integer result = jdbc.query(sql, (rs, rowNum) -> 1, id)
                .stream()
                .findFirst()
                .orElse(null);
        return result != null;
    }

    @Override
    public Film create(Film film) {
        if (film == null) {
            log.warn("Ошибка создания фильма: передан пустой запрос");
            throw new ValidationException("Фильм не может быть null");
        }
        String sql = "INSERT INTO films (name, description, release_date, duration, mpa_id) "
                + "VALUES (?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, film.getName());
            ps.setString(2, film.getDescription());
            ps.setDate(3, Date.valueOf(film.getReleaseDate()));
            ps.setInt(4, film.getDuration());
            if (film.getMpa() != null && film.getMpa().getId() != null) {
                ps.setLong(5, film.getMpa().getId());
            } else {
                ps.setNull(5, Types.INTEGER);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Не удалось сохранить фильм: не получен сгенерированный id");
        }
        film.setId(key.longValue());
        saveFilmGenres(film.getId(), film.getGenres());
        log.info("Добавлен новый фильм в БД: {}", film);
        return findById(film.getId()).orElseThrow(() ->
                new NotFoundException("Фильм с id = " + film.getId() + " не найден"));
    }

    @Override
    public Film update(Film film) {
        if (film == null) {
            log.warn("Ошибка обновления фильма: передан пустой запрос");
            throw new ValidationException("Фильм не может быть null");
        }
        if (film.getId() == null) {
            log.warn("Ошибка обновления фильма: не указан id");
            throw new ValidationException("Id фильма должен быть указан");
        }
        String sql = "UPDATE films SET name = ?, description = ?, release_date = ?, duration = ?, mpa_id = ? "
                + "WHERE film_id = ?";
        Long mpaId = (film.getMpa() != null) ? film.getMpa().getId() : null;
        int updated = jdbc.update(sql,
                film.getName(),
                film.getDescription(),
                Date.valueOf(film.getReleaseDate()),
                film.getDuration(),
                mpaId,
                film.getId());
        if (updated == 0) {
            log.warn("Ошибка обновления фильма: фильм с id = {} не найден", film.getId());
            throw new NotFoundException("Фильм с id = " + film.getId() + " не найден");
        }
        jdbc.update("DELETE FROM film_genres WHERE film_id = ?", film.getId());
        saveFilmGenres(film.getId(), film.getGenres());
        log.info("Обновлён фильм в БД: {}", film);
        return findById(film.getId()).orElseThrow(() ->
                new NotFoundException("Фильм с id = " + film.getId() + " не найден"));
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            log.warn("Ошибка удаления фильма: не указан id");
            throw new ValidationException("Id фильма должен быть указан");
        }
        int deleted = jdbc.update("DELETE FROM films WHERE film_id = ?", id);
        if (deleted == 0) {
            log.warn("Ошибка удаления фильма: фильм с id = {} не найден", id);
            throw new NotFoundException("Фильм с id = " + id + " не найден");
        }
        log.info("Удалён фильм из БД с id = {}", id);
    }

    @Override
    public void addLike(Long filmId, Long userId) {
        String sql = "MERGE INTO film_likes (film_id, user_id) KEY (film_id, user_id) VALUES (?, ?)";
        jdbc.update(sql, filmId, userId);
    }

    @Override
    public void removeLike(Long filmId, Long userId) {
        jdbc.update("DELETE FROM film_likes WHERE film_id = ? AND user_id = ?", filmId, userId);
    }

    @Override
    public List<Film> findPopular(int count) {
        String sql = "SELECT f.film_id, f.name, f.description, f.release_date, f.duration, "
                + "f.mpa_id, m.name AS mpa_name "
                + "FROM films f "
                + "LEFT JOIN mpa_ratings m ON f.mpa_id = m.mpa_id "
                + "LEFT JOIN film_likes fl ON f.film_id = fl.film_id "
                + "GROUP BY f.film_id, f.name, f.description, f.release_date, f.duration, f.mpa_id, m.name "
                + "ORDER BY COUNT(fl.user_id) DESC, f.film_id ASC "
                + "LIMIT ?";
        List<Film> films = jdbc.query(sql, filmRowMapper, count);
        enrichFilms(films);
        return films;
    }

    private void saveFilmGenres(Long filmId, Set<Genre> genres) {
        if (genres == null || genres.isEmpty()) {
            return;
        }
        String sql = "MERGE INTO film_genres (film_id, genre_id) KEY (film_id, genre_id) VALUES (?, ?)";
        List<Object[]> batchArgs = genres.stream()
                .filter(g -> g != null && g.getId() != null)
                .map(Genre::getId)
                .distinct()
                .map(genreId -> new Object[]{filmId, genreId})
                .toList();
        if (!batchArgs.isEmpty()) {
            jdbc.batchUpdate(sql, batchArgs);
        }
    }

    private void enrichFilms(List<Film> films) {
        if (films.isEmpty()) {
            return;
        }
        Map<Long, Film> filmById = films.stream()
                .collect(Collectors.toMap(Film::getId, f -> f, (a, b) -> a));
        String placeholders = String.join(",", Collections.nCopies(filmById.size(), "?"));
        Object[] params = filmById.keySet().toArray();

        String genresSql = "SELECT fg.film_id, g.genre_id, g.name "
                + "FROM film_genres fg "
                + "JOIN genres g ON fg.genre_id = g.genre_id "
                + "WHERE fg.film_id IN (" + placeholders + ") "
                + "ORDER BY fg.film_id, g.genre_id";
        jdbc.query(genresSql, rs -> {
            Film film = filmById.get(rs.getLong("film_id"));
            if (film != null) {
                film.getGenres().add(new Genre(rs.getLong("genre_id"), rs.getString("name")));
            }
        }, params);

        String likesSql = "SELECT film_id, user_id FROM film_likes WHERE film_id IN (" + placeholders + ")";
        jdbc.query(likesSql, rs -> {
            Film film = filmById.get(rs.getLong("film_id"));
            if (film != null) {
                film.getLikes().add(rs.getLong("user_id"));
            }
        }, params);
    }
}
