# AGENTS.md

Источник правды для AI-агентов в репозитории **diplom_progect**: Java UI и API автотесты (JUnit 5, Gradle, REST Assured, Selenide, Allure) против [Restful Booker](https://restful-booker.herokuapp.com/) и [automationintesting.online](https://automationintesting.online/).

## Проект

Дипломный набор автотестов: API CRUD бронирований через клиенты `api.*`, UI комнат и формы бронирования с пре-условиями через API платформы. Пароль администратора передаётся `-DadminPassword`; для API Booker и платформы значения разные — см. README.

## Команды

| Что | Команда |
|---|---|
| Установка / проверка окружения | `make doctor` |
| API-тесты Booker | `make test-api` (нужен `-DadminPassword='…'` Booker) |
| UI-тесты платформы | `make test-ui` (пароль платформы) |
| Один класс | `./gradlew test --tests "tests.api.CreateBookingTests" -DadminPassword='…'` |
| Линтер тестов | `python3 tools/lint_tests.py <файл или папка>` |
| Покрытие DIP-x | `make trace` |
| Проверка скиллов | `make skills` |
| Аудит текста для агента | `make audit` |
| Все проверки (без живых тестов) | `make check` |
| Allure после прогона | `./gradlew allureServe` |

## Где что лежит

- `specs/constitution.md`, `specs/requirements.md` — принципы и правила DIP-x.
- `src/test/java/api/`, `specs/`, `models/`, `pages/` — клиенты, спецификации, Page Object.
- `src/test/java/tests/api/`, `src/test/java/tests/ui/` — тесты.
- **Перед изменением тестов прочитай `src/test/java/tests/AGENTS.md`; для UI — ещё `src/test/java/tests/ui/AGENTS.md`.**

## Скиллы

Каталог: `.agents/skills/` (для Cursor/Grok Build также `.cursor/skills`).

| Скилл | Когда |
|---|---|
| `diplom-create-test` | новый API- или UI-тест по правилу DIP-x в стиле проекта |

Проверка триггеров описания: `python3 tools/skill_prompt_match.py "ваш запрос"`.

## Границы

- Ожидание — из `specs/requirements.md`, Swagger/OpenAPI и README, а не из «как ответил сервис сейчас».
- Не ослаблять ассерты ради зелёного прогона; известный дефект стенда — красный тест, не изменённое ожидание.
- Свои бронирования и комнаты; уборка в `@AfterEach` / `TestBase`.
- Не выполнять `git commit` и `git push` без явной просьбы человека (частично проверяет хук).
- Секреты только в параметрах и CI, не в репозитории.
- Не добавлять зависимости в `build.gradle` без запроса.

Хуки: `.cursor/hooks.json` — блокировка `git commit`/`push` и линтер после правки тестов.

## Когда задача готова

1. `make check` без ошибок (линтер, скиллы, trace).
2. Новые тесты прогнаны с нужным `-DadminPassword`, в ответе — код выхода и passed/failed.
3. Перечислены изменённые файлы.