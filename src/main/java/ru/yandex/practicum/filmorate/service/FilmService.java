package ru.yandex.practicum.filmorate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.storage.FilmStorage;
import ru.yandex.practicum.filmorate.storage.GenreStorage;
import ru.yandex.practicum.filmorate.storage.MpaStorage;
import ru.yandex.practicum.filmorate.storage.UserStorage;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class FilmService {
    private static final int MAX_DESCRIPTION_LENGTH = 200;
    private static final LocalDate CINEMA_BIRTHDAY = LocalDate.of(1895, 12, 28);

    private final FilmStorage filmStorage;
    private final UserStorage userStorage;
    private final MpaStorage mpaStorage;
    private final GenreStorage genreStorage;

    @Autowired
    public FilmService(
            @Qualifier("filmDbStorage") FilmStorage filmStorage,
            @Qualifier("userDbStorage") UserStorage userStorage,
            MpaStorage mpaStorage,
            GenreStorage genreStorage) {
        this.filmStorage = filmStorage;
        this.userStorage = userStorage;
        this.mpaStorage = mpaStorage;
        this.genreStorage = genreStorage;
    }

    public Collection<Film> findAll() {
        return filmStorage.findAll();
    }

    public Film findById(Long id) {
        return filmStorage.findById(id)
                .orElseThrow(() -> {
                    log.warn("Фильм с id = {} не найден", id);
                    return new NotFoundException("Фильм с id = " + id + " не найден");
                });
    }

    public Film create(Film film) {
        validate(film);
        validateReferences(film);
        return filmStorage.create(film);
    }

    public Film update(Film film) {
        validate(film);
        validateReferences(film);
        return filmStorage.update(film);
    }

    public void addLike(Long filmId, Long userId) {
        verifyFilmExists(filmId);
        verifyUserExists(userId);
        filmStorage.addLike(filmId, userId);
        log.info("Пользователь с id = {} поставил лайк фильму с id = {}", userId, filmId);
    }

    public void removeLike(Long filmId, Long userId) {
        verifyFilmExists(filmId);
        verifyUserExists(userId);
        filmStorage.removeLike(filmId, userId);
        log.info("Пользователь с id = {} удалил лайк у фильма с id = {}", userId, filmId);
    }

    public List<Film> getPopular(Integer count) {
        if (count == null || count <= 0) {
            log.warn("Ошибка получения популярных фильмов: некорректный count = {}", count);
            throw new ValidationException("Параметр count должен быть положительным числом");
        }
        log.debug("Запрос {} наиболее популярных фильмов", count);
        return filmStorage.findPopular(count);
    }

    private void verifyFilmExists(Long filmId) {
        if (filmId == null) {
            log.warn("Ошибка проверки фильма: не указан id");
            throw new ValidationException("Id фильма должен быть указан");
        }
        if (!filmStorage.existsById(filmId)) {
            log.warn("Фильм с id = {} не найден", filmId);
            throw new NotFoundException("Фильм с id = " + filmId + " не найден");
        }
    }

    private void verifyUserExists(Long userId) {
        if (userId == null) {
            log.warn("Ошибка проверки пользователя: не указан id");
            throw new ValidationException("Id пользователя должен быть указан");
        }
        if (!userStorage.existsById(userId)) {
            log.warn("Пользователь с id = {} не найден", userId);
            throw new NotFoundException("Пользователь с id = " + userId + " не найден");
        }
    }

    private void validateReferences(Film film) {
        if (film.getMpa() != null) {
            Long mpaId = film.getMpa().getId();
            if (mpaId == null) {
                throw new ValidationException("Id рейтинга MPA должен быть указан");
            }
            if (mpaStorage != null && !mpaStorage.existsById(mpaId)) {
                log.warn("Рейтинг MPA с id = {} не найден", mpaId);
                throw new NotFoundException("Рейтинг MPA с id = " + mpaId + " не найден");
            }
        }
        if (film.getGenres() != null && !film.getGenres().isEmpty()) {
            Set<Long> genreIds = new LinkedHashSet<>();
            for (Genre genre : film.getGenres()) {
                if (genre == null || genre.getId() == null) {
                    throw new ValidationException("Id жанра должен быть указан");
                }
                genreIds.add(genre.getId());
            }
            if (genreStorage != null) {
                Set<Long> foundIds = genreStorage.findByIds(genreIds).stream()
                        .map(Genre::getId)
                        .collect(Collectors.toSet());
                for (Long genreId : genreIds) {
                    if (!foundIds.contains(genreId)) {
                        log.warn("Жанр с id = {} не найден", genreId);
                        throw new NotFoundException("Жанр с id = " + genreId + " не найден");
                    }
                }
            }
        }
    }

    private void validate(Film film) {
        if (film == null) {
            log.warn("Ошибка валидации фильма: передан пустой запрос");
            throw new ValidationException("Фильм не может быть null");
        }
        if (film.getName() == null || film.getName().isBlank()) {
            log.warn("Ошибка валидации фильма: пустое название");
            throw new ValidationException("Название фильма не может быть пустым");
        }
        if (film.getDescription() != null && film.getDescription().length() > MAX_DESCRIPTION_LENGTH) {
            log.warn("Ошибка валидации фильма: длина описания {} превышает {}",
                    film.getDescription().length(), MAX_DESCRIPTION_LENGTH);
            throw new ValidationException("Максимальная длина описания — 200 символов");
        }
        if (film.getReleaseDate() == null || film.getReleaseDate().isBefore(CINEMA_BIRTHDAY)) {
            log.warn("Ошибка валидации фильма: некорректная дата релиза {}", film.getReleaseDate());
            throw new ValidationException("Дата релиза не может быть раньше 28 декабря 1895 года");
        }
        if (film.getDuration() == null || film.getDuration() <= 0) {
            log.warn("Ошибка валидации фильма: некорректная продолжительность {}", film.getDuration());
            throw new ValidationException("Продолжительность фильма должна быть положительным числом");
        }
    }
}
