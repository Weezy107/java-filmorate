package ru.yandex.practicum.filmorate;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.Mpa;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.FilmDbStorage;
import ru.yandex.practicum.filmorate.storage.GenreDbStorage;
import ru.yandex.practicum.filmorate.storage.MpaDbStorage;
import ru.yandex.practicum.filmorate.storage.UserDbStorage;
import ru.yandex.practicum.filmorate.storage.mapper.FilmRowMapper;
import ru.yandex.practicum.filmorate.storage.mapper.GenreRowMapper;
import ru.yandex.practicum.filmorate.storage.mapper.MpaRowMapper;
import ru.yandex.practicum.filmorate.storage.mapper.UserRowMapper;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JdbcTest
@AutoConfigureTestDatabase
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Import({
        UserDbStorage.class,
        FilmDbStorage.class,
        MpaDbStorage.class,
        GenreDbStorage.class,
        UserRowMapper.class,
        FilmRowMapper.class,
        MpaRowMapper.class,
        GenreRowMapper.class
})
class FilmorateDbStorageTests {
    private final UserDbStorage userStorage;
    private final FilmDbStorage filmStorage;
    private final MpaDbStorage mpaStorage;
    private final GenreDbStorage genreStorage;

    private User buildUser(String email, String login, String name) {
        User user = new User();
        user.setEmail(email);
        user.setLogin(login);
        user.setName(name);
        user.setBirthday(LocalDate.of(1995, 5, 15));
        return user;
    }

    private Film buildFilm(String name, Long mpaId, Long... genreIds) {
        Film film = new Film();
        film.setName(name);
        film.setDescription("Описание фильма " + name);
        film.setReleaseDate(LocalDate.of(2014, 11, 6));
        film.setDuration(120);
        if (mpaId != null) {
            film.setMpa(new Mpa(mpaId, null));
        }
        Set<Genre> genres = new LinkedHashSet<>();
        for (Long genreId : genreIds) {
            genres.add(new Genre(genreId, null));
        }
        film.setGenres(genres);
        return film;
    }

    @Test
    void testMpaFindAllAndFindById() {
        List<Mpa> ratings = mpaStorage.findAll();
        assertThat(ratings).hasSize(5);
        assertThat(ratings.get(0)).hasFieldOrPropertyWithValue("id", 1L)
                .hasFieldOrPropertyWithValue("name", "G");
        assertThat(ratings.get(4)).hasFieldOrPropertyWithValue("id", 5L)
                .hasFieldOrPropertyWithValue("name", "NC-17");

        assertThat(mpaStorage.findById(3L))
                .isPresent()
                .hasValueSatisfying(m -> assertThat(m.getName()).isEqualTo("PG-13"));
        assertThat(mpaStorage.findById(999L)).isEmpty();
        assertThat(mpaStorage.existsById(1L)).isTrue();
        assertThat(mpaStorage.existsById(999L)).isFalse();
        assertThat(mpaStorage.existsById(null)).isFalse();
    }

    @Test
    void testGenreFindAllAndFindById() {
        List<Genre> genres = genreStorage.findAll();
        assertThat(genres).hasSize(6);
        assertThat(genres.get(0)).hasFieldOrPropertyWithValue("id", 1L)
                .hasFieldOrPropertyWithValue("name", "Комедия");
        assertThat(genres.get(5)).hasFieldOrPropertyWithValue("id", 6L)
                .hasFieldOrPropertyWithValue("name", "Боевик");

        assertThat(genreStorage.findById(2L))
                .isPresent()
                .hasValueSatisfying(g -> assertThat(g.getName()).isEqualTo("Драма"));
        assertThat(genreStorage.findById(999L)).isEmpty();
        assertThat(genreStorage.findByIds(List.of(1L, 3L, 999L)))
                .extracting(Genre::getId)
                .containsExactly(1L, 3L);
        assertThat(genreStorage.findByIds(List.of())).isEmpty();
    }

    @Test
    void testUserCrudOperations() {
        User created = userStorage.create(buildUser("a@test.com", "loginA", "User A"));
        assertThat(created.getId()).isNotNull();

        Optional<User> found = userStorage.findById(created.getId());
        assertThat(found)
                .isPresent()
                .hasValueSatisfying(u -> {
                    assertThat(u.getId()).isEqualTo(created.getId());
                    assertThat(u.getEmail()).isEqualTo("a@test.com");
                    assertThat(u.getLogin()).isEqualTo("loginA");
                });

        userStorage.create(buildUser("b@test.com", "loginB", "User B"));
        Collection<User> all = userStorage.findAll();
        assertThat(all).hasSize(2);

        created.setName("Updated A");
        User updated = userStorage.update(created);
        assertThat(updated.getName()).isEqualTo("Updated A");

        userStorage.delete(created.getId());
        assertThat(userStorage.findById(created.getId())).isEmpty();
        assertThat(userStorage.existsById(created.getId())).isFalse();
        assertThat(userStorage.existsById(null)).isFalse();
        assertThatThrownBy(() -> userStorage.delete(999L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void testOneWayFriendshipConfirmationAndCommonFriends() {
        User u1 = userStorage.create(buildUser("u1@test.com", "u1", "User 1"));
        User u2 = userStorage.create(buildUser("u2@test.com", "u2", "User 2"));
        User common = userStorage.create(buildUser("u3@test.com", "u3", "User 3"));

        userStorage.addFriend(u1.getId(), u2.getId());
        assertThat(userStorage.findFriends(u1.getId())).extracting(User::getId).containsExactly(u2.getId());
        assertThat(userStorage.findFriends(u2.getId())).isEmpty();
        assertThat(userStorage.findById(u1.getId()).orElseThrow().getFriends())
                .containsEntry(u2.getId(), FriendshipStatus.UNCONFIRMED);

        userStorage.addFriend(u2.getId(), u1.getId());
        assertThat(userStorage.findById(u1.getId()).orElseThrow().getFriends())
                .containsEntry(u2.getId(), FriendshipStatus.CONFIRMED);
        assertThat(userStorage.findById(u2.getId()).orElseThrow().getFriends())
                .containsEntry(u1.getId(), FriendshipStatus.CONFIRMED);

        userStorage.addFriend(u1.getId(), common.getId());
        userStorage.addFriend(u2.getId(), common.getId());
        assertThat(userStorage.findCommonFriends(u1.getId(), u2.getId()))
                .extracting(User::getId)
                .containsExactly(common.getId());

        userStorage.removeFriend(u1.getId(), u2.getId());
        assertThat(userStorage.findFriends(u1.getId())).extracting(User::getId).containsExactly(common.getId());
        assertThat(userStorage.findById(u2.getId()).orElseThrow().getFriends())
                .containsEntry(u1.getId(), FriendshipStatus.UNCONFIRMED);
    }

    @Test
    void testFilmCrudLikesAndPopular() {
        Film f1 = filmStorage.create(buildFilm("Фильм 1", 1L, 1L, 2L));
        assertThat(f1.getId()).isNotNull();
        assertThat(f1.getMpa()).isEqualTo(new Mpa(1L, "G"));
        assertThat(f1.getMpa().getName()).isEqualTo("G");
        assertThat(f1.getGenres()).extracting(Genre::getName).containsExactly("Комедия", "Драма");

        Film f2 = filmStorage.create(buildFilm("Фильм 2", 3L, 6L));
        assertThat(filmStorage.findAll()).hasSize(2);

        f1.setName("Фильм 1 обновлён");
        f1.setMpa(new Mpa(4L, null));
        f1.setGenres(new LinkedHashSet<>(List.of(new Genre(3L, null))));
        Film updated = filmStorage.update(f1);
        assertThat(updated.getName()).isEqualTo("Фильм 1 обновлён");
        assertThat(updated.getMpa().getName()).isEqualTo("R");
        assertThat(updated.getGenres()).extracting(Genre::getName).containsExactly("Мультфильм");

        User u1 = userStorage.create(buildUser("l1@test.com", "l1", "Liker 1"));
        User u2 = userStorage.create(buildUser("l2@test.com", "l2", "Liker 2"));

        filmStorage.addLike(f2.getId(), u1.getId());
        filmStorage.addLike(f2.getId(), u2.getId());
        filmStorage.addLike(f2.getId(), u2.getId());
        filmStorage.addLike(f1.getId(), u1.getId());

        List<Film> popular = filmStorage.findPopular(10);
        assertThat(popular).extracting(Film::getId).containsExactly(f2.getId(), f1.getId());
        assertThat(filmStorage.findPopular(1)).extracting(Film::getId).containsExactly(f2.getId());

        filmStorage.removeLike(f2.getId(), u1.getId());
        filmStorage.removeLike(f2.getId(), u2.getId());
        assertThat(filmStorage.findPopular(10)).extracting(Film::getId).containsExactly(f1.getId(), f2.getId());

        filmStorage.delete(f2.getId());
        assertThat(filmStorage.findById(f2.getId())).isEmpty();
        assertThat(filmStorage.existsById(f1.getId())).isTrue();
        assertThat(filmStorage.existsById(f2.getId())).isFalse();
        assertThat(filmStorage.existsById(null)).isFalse();
        assertThatThrownBy(() -> filmStorage.delete(999L)).isInstanceOf(NotFoundException.class);
    }
}
