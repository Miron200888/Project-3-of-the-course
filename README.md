# PassNote

## Замысел проекта


Менеджер паролей для Android с синхронизацией через собственный сервер.
Курсовой проект по дисциплине «Проектная деятельность 3», СибГИУ, кафедра ПИТиП.

## Состояние

Готов этап 3: приложением можно пользоваться как локальным менеджером паролей. Записи четырёх типов создаются, ищутся, редактируются и удаляются. Генератора паролей и синхронизации пока нет.



## Структура

```
/android              Android-приложение (Kotlin, Jetpack Compose)
/server               сервер (Kotlin, Ktor)
/docs                 документация
docker-compose.yml    сервер + PostgreSQL
```

## Сборка и запуск

### Что нужно установить

- JDK 17.
- Android Studio (она сама поставит Android SDK) — для приложения.
- Docker Desktop — только для запуска сервера в контейнере.

Проект должен лежать в папке без кириллицы и пробелов в пути.

### Android-приложение

Проще всего: открыть папку `android` в Android Studio и нажать Run.

Из командной строки, в папке `android`:

```
gradlew assembleDebug
```

Готовый файл: `android/app/build/outputs/apk/debug/app-debug.apk`.

Если Android Studio не установлена, создайте файл `android/local.properties` с путём к SDK:

```
sdk.dir=C\:/Android/Sdk
```

Проверки перед коммитом:

```
gradlew ktlintCheck testDebugUnitTest lintDebug
```

Исправить стиль кода автоматически: `gradlew ktlintFormat`.

Тесты базы данных выполняются на запущенном эмуляторе или подключённом телефоне:

```
gradlew :core:database:connectedDebugAndroidTest
```

### Сервер

Без Docker, в папке `server`:

```
gradlew run
```

Сервер слушает порт 8080. Проверка: открыть `http://localhost:8080/health`, в ответ придёт `{"status":"ok"}`.

Тесты: `gradlew ktlintCheck test`.

В Docker, в корне репозитория:

```
copy .env.example .env
docker compose up --build
```

В файле `.env` нужно заменить пароль базы и ключ JWT на свои. Файл `.env` в репозиторий не попадает.

<details>
<summary>Исходное описание команды</summary>

# -3-
Проект а именно мобильное приложение для хранения паролей и прочих ключей доступа.

</details>
