![ER-диаграмма](docs/er-diagram.png)

### Получение всех фильмов
```sql
SELECT *
FROM films;
```

### Получение всех пользователей
```sql
SELECT *
FROM users;
```

### Получение топ-10 наиболее популярных фильмов
```sql
SELECT f.film_id, f.name, COUNT(fl.user_id) AS likes
FROM films f
LEFT JOIN film_likes fl ON f.film_id = fl.film_id
GROUP BY f.film_id, f.name
ORDER BY likes DESC
LIMIT 10;
```

### Получение списка общих друзей двух пользователей
```sql
SELECT u.*
FROM friendships f1
JOIN friendships f2 ON f1.friend_id = f2.friend_id
JOIN users u ON f1.friend_id = u.user_id
WHERE f1.user_id = 1 AND f2.user_id = 2;
```
