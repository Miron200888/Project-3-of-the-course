# База данных PassNote

Состояние на этап 3. Здесь описана локальная база на телефоне. Серверная база появится на этапе 5.

## Общие сведения

| | |
|---|---|
| СУБД | SQLite |
| Шифрование | SQLCipher: файл базы зашифрован целиком, AES-256 |
| Доступ из кода | Room: запросы проверяются при компиляции |
| Файл | `vault.db` в закрытой папке приложения |
| Версия схемы | 1 |
| Снимок схемы | `android/core/database/schemas/…/1.json` — создаётся автоматически при сборке |

Ключ базы выводится из DEK (см. `ARCHITECTURE.md`, раздел 4). Пока хранилище заблокировано, базу открыть нельзя: без ключа это набор случайных байт.

Обёртки DEK лежат не в базе, а в отдельном файле `vault_keys` — иначе базу было бы нечем открыть.

## Логическая модель

Запись хранилища состоит из общей части (`ITEMS`) и части, зависящей от типа: у записи ровно одна строка в одной из четырёх таблиц `*_DETAILS`. У записи может быть категория, сколько угодно тегов и сколько угодно своих полей.

```mermaid
erDiagram
    CATEGORIES ||--o{ ITEMS : "содержит"
    ITEMS ||--o| LOGIN_DETAILS : "логин и пароль"
    ITEMS ||--o| CARD_DETAILS : "банковская карта"
    ITEMS ||--o| PIN_DETAILS : "PIN-код или ключ"
    ITEMS ||--o| DOCUMENT_DETAILS : "документ или заметка"
    ITEMS ||--o{ CUSTOM_FIELDS : "свои поля"
    ITEMS ||--o{ ITEM_TAGS : ""
    TAGS ||--o{ ITEM_TAGS : ""

    ITEMS {
        text id PK
        text type
        text title
        text note
        text category_id FK
        text search_text
        int is_favorite
        int created_at
        int updated_at
        int last_used_at
        int is_deleted
        int is_dirty
        int server_revision
    }
    LOGIN_DETAILS {
        text item_id PK
        text username
        text password
        text url
        int password_changed_at
    }
    CARD_DETAILS {
        text item_id PK
        text number
        text expiry
        text cvv
        text holder
    }
    PIN_DETAILS {
        text item_id PK
        text code
    }
    DOCUMENT_DETAILS {
        text item_id PK
        text content
    }
    CUSTOM_FIELDS {
        int id PK
        text item_id FK
        text name
        text value
        int is_hidden
        int position
    }
    CATEGORIES {
        text id PK
        text name UK
    }
    TAGS {
        text id PK
        text name UK
    }
    ITEM_TAGS {
        text item_id PK
        text tag_id PK
    }
    ACCOUNT {
        int id PK
        blob seed_entropy
        blob public_key
    }
```

Связи:

| Связь | Вид | При удалении родителя |
|---|---|---|
| Категория → записи | один ко многим | у записей категория сбрасывается (`SET NULL`) |
| Запись → поля типа | один к одному | строка удаляется (`CASCADE`) |
| Запись → свои поля | один ко многим | строки удаляются (`CASCADE`) |
| Запись ↔ теги | многие ко многим через `item_tags` | связи удаляются (`CASCADE`) |

Таблица `account` ни с чем не связана: в базе один аккаунт, и все записи принадлежат ему.

Нормализация: поля, зависящие от типа, вынесены в отдельные таблицы, поэтому в `items` нет столбцов, пустых у большинства записей. Категории и теги хранятся по одному разу и связаны с записями ключами.

## Физическая модель

Логические значения хранятся как `INTEGER` 0 или 1, время — как миллисекунды Unix.

### `items` — записи хранилища

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `id` | TEXT | PRIMARY KEY, NOT NULL | UUID записи. Совпадёт с идентификатором на сервере |
| `type` | TEXT | NOT NULL | Тип: `LOGIN`, `PIN`, `DOCUMENT`, `CARD` |
| `title` | TEXT | NOT NULL | Название |
| `note` | TEXT | NOT NULL | Комментарий |
| `category_id` | TEXT | NULL, FK → `categories.id` | Категория |
| `search_text` | TEXT | NOT NULL | Текст для поиска в нижнем регистре: название, логин, сайт, категория, теги |
| `is_favorite` | INTEGER | NOT NULL | 1 — запись в избранном |
| `created_at` | INTEGER | NOT NULL | Время создания |
| `updated_at` | INTEGER | NOT NULL | Время изменения. По нему решаются конфликты синхронизации |
| `last_used_at` | INTEGER | NULL | Когда запись последний раз открывали или копировали |
| `is_deleted` | INTEGER | NOT NULL | 1 — запись удалена, осталась пустая отметка для синхронизации |
| `is_dirty` | INTEGER | NOT NULL | 1 — есть изменения, не отправленные на сервер |
| `server_revision` | INTEGER | NOT NULL | Последняя известная ревизия на сервере |

Индексы: по `type` (фильтр по плиткам), по `title` (сортировка), по `category_id`.

### `login_details` — логин и пароль

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `item_id` | TEXT | PRIMARY KEY, FK → `items.id` | Запись |
| `username` | TEXT | NOT NULL | Логин или почта |
| `password` | TEXT | NOT NULL | Пароль |
| `url` | TEXT | NOT NULL | Сайт или пакет приложения, нужен для автозаполнения |
| `password_changed_at` | INTEGER | NOT NULL | Когда пароль последний раз менялся. Нужно для поиска старых паролей |

### `card_details` — банковская карта

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `item_id` | TEXT | PRIMARY KEY, FK → `items.id` | Запись |
| `number` | TEXT | NOT NULL | Номер карты |
| `expiry` | TEXT | NOT NULL | Срок действия |
| `cvv` | TEXT | NOT NULL | Код на обороте |
| `holder` | TEXT | NOT NULL | Держатель |

### `pin_details` — PIN-код или ключ

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `item_id` | TEXT | PRIMARY KEY, FK → `items.id` | Запись |
| `code` | TEXT | NOT NULL | PIN-код, ключ или код |

### `document_details` — документ или заметка

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `item_id` | TEXT | PRIMARY KEY, FK → `items.id` | Запись |
| `content` | TEXT | NOT NULL | Номер документа или текст заметки |

### `custom_fields` — свои поля записи

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `id` | INTEGER | PRIMARY KEY AUTOINCREMENT | Номер строки |
| `item_id` | TEXT | NOT NULL, FK → `items.id` | Запись |
| `name` | TEXT | NOT NULL | Название поля |
| `value` | TEXT | NOT NULL | Значение |
| `is_hidden` | INTEGER | NOT NULL | 1 — значение скрывается точками, как пароль |
| `position` | INTEGER | NOT NULL | Порядок поля в записи |

Индекс по `item_id`.

### `categories` и `tags`

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `id` | TEXT | PRIMARY KEY | UUID |
| `name` | TEXT | NOT NULL, UNIQUE | Название |

Категория или тег, на которые не ссылается ни одна запись, удаляются автоматически.

### `item_tags` — связь записей и тегов

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `item_id` | TEXT | PRIMARY KEY (составной), FK → `items.id` | Запись |
| `tag_id` | TEXT | PRIMARY KEY (составной), FK → `tags.id` | Тег |

Индекс по `tag_id`.

### `account` — данные аккаунта

В таблице не больше одной строки. В режиме без аккаунта она пуста.

| Поле | Тип | Ограничения | Назначение |
|---|---|---|---|
| `id` | INTEGER | PRIMARY KEY | Всегда 1 |
| `seed_entropy` | BLOB | NOT NULL | 16 байт, из которых восстанавливается сид-фраза |
| `public_key` | BLOB | NOT NULL | Открытый ключ Ed25519 — идентификатор аккаунта на сервере |

## Запросы

Все запросы лежат в `android/core/database/…/room/PassNoteDatabase.kt`.

### 1. Счётчики на плитках главного экрана

```sql
SELECT type, COUNT(*) AS count
FROM items
WHERE is_deleted = 0
GROUP BY type
```

### 2. Список записей с отбором и поиском

Один запрос обслуживает и список хранилища, и поиск на главном экране. Параметр, равный `NULL`, нулю или пустой строке, выключает своё условие.

```sql
SELECT i.id, i.type, i.title, i.is_favorite,
       l.username AS username, c.number AS card_number
FROM items i
LEFT JOIN login_details l ON l.item_id = i.id
LEFT JOIN card_details c ON c.item_id = i.id
WHERE i.is_deleted = 0
  AND (:type IS NULL OR i.type = :type)
  AND (:favoritesOnly = 0 OR i.is_favorite = 1)
  AND (:recentOnly = 0 OR i.last_used_at IS NOT NULL)
  AND (:pattern = '' OR i.search_text LIKE :pattern ESCAPE '\')
ORDER BY
  CASE WHEN :recentOnly = 1 THEN i.last_used_at END DESC,
  i.title COLLATE NOCASE ASC
LIMIT CASE WHEN :recentOnly = 1 THEN 20 ELSE -1 END
```

- `LEFT JOIN` нужен ради подзаголовка строки: логин у паролей, последние четыре цифры у карт.
- «Недавние» сортируются по времени использования и ограничены 20 строками, остальные списки — по алфавиту.
- Поиск идёт по полю `search_text`, а не по `title`: оператор `LIKE` в SQLite не умеет сравнивать кириллицу без учёта регистра, поэтому текст заранее приводится к нижнему регистру в приложении.
- Символы `%` и `_` из строки поиска экранируются, чтобы искать именно их.
- Пароли, коды и заметки в `search_text` не попадают.

### 3. Чтение одной записи

```sql
SELECT * FROM items WHERE id = :id AND is_deleted = 0;
SELECT * FROM login_details WHERE item_id = :itemId;      -- или card_details, pin_details, document_details
SELECT * FROM custom_fields WHERE item_id = :itemId ORDER BY position;
SELECT name FROM categories WHERE id = :id;
```

### 4. Теги записи (соединение «многие ко многим»)

```sql
SELECT t.name
FROM tags t
JOIN item_tags it ON it.tag_id = t.id
WHERE it.item_id = :itemId
ORDER BY t.name
```

### 5. Сохранение записи

Выполняется одной транзакцией: либо сохраняется всё, либо ничего.

1. Найти категорию по названию или создать её.
2. Вставить или обновить строку `items` (`INSERT … ON CONFLICT DO UPDATE`).
3. Заменить строку в таблице полей типа.
4. Заменить свои поля и связи с тегами.
5. Удалить категории и теги, которые больше никем не используются:

```sql
DELETE FROM categories
WHERE id NOT IN (SELECT category_id FROM items WHERE category_id IS NOT NULL);

DELETE FROM tags
WHERE id NOT IN (SELECT tag_id FROM item_tags);
```

### 6. Удаление записи

Секреты стираются сразу, а строка `items` остаётся пустой отметкой: синхронизация должна сообщить об удалении серверу.

```sql
DELETE FROM login_details WHERE item_id = :id;   -- и остальные таблицы полей, свои поля, теги
UPDATE items
SET is_deleted = 1, is_dirty = 1, title = '', note = '', search_text = '',
    category_id = NULL, is_favorite = 0, last_used_at = NULL, updated_at = :now
WHERE id = :id;
```

### 7. Избранное и «недавние»

```sql
UPDATE items SET is_favorite = :isFavorite, is_dirty = 1, updated_at = :now WHERE id = :id;
UPDATE items SET last_used_at = :now WHERE id = :id;
```

Отметка об использовании не помечает запись изменённой: на сервер она не отправляется.

### 8. Подсказки категорий и тегов

```sql
SELECT name FROM categories ORDER BY name;
SELECT name FROM tags ORDER BY name;
```

Запросы 1, 2 и 8 возвращают живой поток: при изменении таблиц экран обновляется сам.

Запросы статистики («здоровье паролей») добавятся на этапе 6.

## Как это проверено

Репозиторий проверяется 12 тестами на настоящей базе (Room поверх SQLCipher) в эмуляторе: `gradlew :core:database:connectedDebugAndroidTest`. Тесты покрывают сохранение и чтение всех типов, фильтры, поиск по кириллице, экранирование `%` и `_`, удаление со стиранием секретов, очистку неиспользуемых категорий и тегов, шифрование файла и отказ при чужом ключе.

## Что лежит вне базы

Файл `vault_keys` (DataStore). Секретов в открытом виде в нём нет.

| Ключ | Содержимое |
|---|---|
| `mode` | Режим: `LOCAL` или `ACCOUNT` |
| `password_wrap` | DEK, зашифрованный ключом из мастер-пароля, плюс соль и параметры Argon2id |
| `seed_wrap` | DEK, зашифрованный ключом из сид-фразы. Только в режиме `ACCOUNT` |
| `biometric_wrap` | DEK, зашифрованный ключом из Android Keystore. Только если включена биометрия |
| `failed_attempts` | Число неверных вводов мастер-пароля подряд |
| `locked_until` | Время, до которого вход запрещён |
