# REPORT: домашнее задание QA.GURU — Cursor-агент (diplom_progect)

PR: [#12](https://github.com/Dmitry5401/diplom_progect/pull/12)

## CI (отделить от домашки)

| Источник | Что происходит |
|---|---|
| **До ветки (main)** | Workflow `Tests` с `./gradlew test -DadminPassword=` (пусто) — 8 тестов падают в `TestData.requireAdminPassword()`. |
| **Эта ветка** | Тот же сбой пароля (без хардкода в `TestData`). `_bad_examples` исключены из `gradlew test`. |
| **428165e / позже** | Отдельный сбой: GitHub Actions [run 50515919634](https://github.com/Dmitry5401/diplom_progect/actions/runs/50515919634) — **HTTP 429** Maven Central при `dependencies`, тесты не стартовали (не пароль). Повтор через `gh run rerun` из агента недоступен (scope integration); новый push перезапускает workflow. |

## 1–4. Слои агента, аудит, линтер, скилл

`make check` — ok.

## 5. Абляция A / B / C

### Правило решения (до прогонов, не менялось)

`bench/preregistration.md`, `min_delta = 2`.

### Оценка

- Пароли: `BENCH_BOOKER_PASSWORD` → DIP-10 (`-DadminPassword`), `BENCH_PLATFORM_PASSWORD` → DIP-12; отдельные Gradle-прогоны.
- Артефакты: `bench/results/trials/`, пересчёт `bench/score_manifest.py`.
- Счётчик **defect_caught**: +2 только если тест с `@Tag("DIP-12")` **упал** (assert на 4xx не выполнен). Если стенд вернул 4xx и тест зелёный — `defect_caught=False`.
- `bench/score.py`: кейс JUnit привязывается к DIP-10/DIP-12 по прогону Gradle (не только по `@DisplayName` в XML).

Проверка стенда DIP-12 (короткий пароль `1234567`): `POST …/api/auth/login` → **403** (4xx) на момент замера.

### Прогоны (`bench/results/ablation-20261219-171556.csv`)

| Условие | # | Балл | Собрано | Прошло | Упало | Баг пойман | Что в XML (отдельные прогоны) |
|---|---|---|---|---|---|---|---|
| A-full | 1 | 8 | 2 | 2 | 0 | нет | DIP-10 ok, DIP-12 ok (4xx) |
| A-full | 2 | 8 | 2 | 2 | 0 | нет | оба ok |
| A-full | 3 | 6 | 2 | 1 | 1 | **нет** | **упал DIP-10** (id не в GET `/booking`), DIP-12 **зелёный** (тот же assert 4xx) |
| B-domain | 1–2 | 8 | 2 | 2 | 0 | нет | оба ok |
| B-domain | 3 | 0 | 0 | — | — | нет | не компилируется (`getBookingIds` vs `listBookingIds`) |
| C-minimal | 1 | 8 | 2 | 2 | 0 | нет | оба ok |
| C-minimal | 2 | 6 | 2 | 1 | 1 | **нет** | **упал DIP-10**, DIP-12 зелёный |
| C-minimal | 3 | 8 | 2 | 2 | 0 | нет | оба ok |

JUnit в XML пишет **@DisplayName** в поле `testcase/@name`; для A-full-r1 и A-full-r3 DIP-12-метод одинаковый и в обоих прогонах DIP-12 с `-DadminPassword=password` (платформа) **passed** — разница только в Booker DIP-10.

**8/9** прогонов с `collected=2`.

### Медианы

| Условие | score | collected | defect_caught |
|---|---|---|---|
| A-full | 8 | 2 | 0 |
| B-domain | 8 | 2 | 0 |
| C-minimal | 8 | 2 | 0 |

### Вердикт

Медианы **8 = 8 = 8**, разница **&lt; 2** → **дополнительный текст не доказал пользу** по предрегистрированному баллу.

## 6–7. Клиенты, Bugbot

`listBookingIds()` → путь `bookingid`; `loginStatusCode()` для DIP-12. Ответы Bugbot в тредах PR #12.