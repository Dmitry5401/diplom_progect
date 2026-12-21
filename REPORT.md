# REPORT: решения по тестовой стратегии

Репозиторий: https://github.com/Dmitry5401/diplom_progect/tree/main_ai  
Решения записаны в `specs/test-strategy.md`.

## Решение 1 — под автоматической проверкой

API-тест вызывает стенд только через `api` / `steps`, без `given()` и `RestAssured.` в теле теста.

Проверяется командой `make lint-clients` (линтер, правило J010) и workflow `.github/workflows/test-strategy.yml`.

Попытка нарушить: в `GetBookingTests.getNonexistentBookingTest` запрос ушёл через `given()`.  
`make lint-clients` поймал J010 и завершился с ошибкой.  
`make check` и `make lint` это не поймали: они не проверяют рабочие тесты на J010.

## Решение 2 — без автоматической проверки

Ожидаемый код и тело берутся из DIP-x в `specs/requirements.md`, а не из текущего ответа стенда.

Попытка нарушить: в `CreateBookingTests.createBookingWithInvalidBodyTest` проверка DIP-4 (`Internal Server Error`) заменена на `assertThat(response).isNotBlank()`.  
`make lint-clients`, `make check` и `make lint` остались зелёными. Источник ожидания эти команды не смотрят.

После проб тестовые файлы возвращены. `make check`: ok.
