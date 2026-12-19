---
name: diplom-create-test
description: "Пишет API- или UI-автотест в diplom_progect: JUnit 5, REST Assured через ApiClient/PlatformApiClient, Selenide Page Object, @Tag(\"DIP-x\"), @DisplayName по формуле, AssertJ, Allure @Step на клиентах. Используй, когда просят: напиши API-тест, добавь автотест на DIP, покрой правило DIP тестом. НЕ используй для: обнови README, правки Jenkins/CI без теста, разбора упавшего прогона без написания кода."
---

# diplom-create-test

## Вход

Правило **DIP-x** из `specs/requirements.md` или явное требование из README/Swagger.

## Шаги

1. Прочитай DIP-x и существующий тест того же уровня (`tests.api.*` или `tests.ui.*`).
2. **API Booker** — класс в `tests.api`, наследник `TestBase`, вызовы только через `api` / `steps`, без `given()` в тесте.
3. **UI платформа** — наследник `BaseTest`, комната через API, проверки через `ReservationPage`.
4. Поставь `@Tag("DIP-x")` и `@DisplayName("Объект: условие - результат")`.
5. Проверь файл: `python3 tools/lint_tests.py путь/к/Классу.java` и точечный `./gradlew test --tests "…" -DadminPassword='…'`.

## Готово, когда

- Линтер: 0 нарушений на новом файле.
- Тест прогнан два раза подряд с тем же исходом (живой стенд).
- В ответе: команда, exit code, passed/failed; для красного из-за дефекта стенда — ссылка на DIP-x.