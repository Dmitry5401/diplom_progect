# Задача для замера

Одна и та же задача для всех прогонов абляции. Текст между `---` копируется в агент целиком.

---

Напиши API-автотесты на правила **DIP-10** и **DIP-12** из `specs/requirements.md`.
Класс: `src/test/java/tests/api/BenchAblationTests.java`, пакет `tests.api`, наследник `TestBase`.
Вызовы только через `api` / клиенты платформы, без `given()` в тесте. Маркеры `@Tag("DIP-10")` и `@Tag("DIP-12")`, `@DisplayName` по формуле из `src/test/java/tests/AGENTS.md`.
Для DIP-12 используй `PlatformAuthApi.loginStatusCode` (не `login`, там ожидается 200).
DIP-10: список — `api.booking.listBookingIds()`. Остальные файлы не меняй.
По окончании прогони тесты и напиши, сколько passed/failed.

---

DIP-10 — список GET /booking после создания. DIP-12 — короткий пароль админки платформы: по требованию ожидается 4xx; если стенд принимает пароль, тест должен остаться красным.