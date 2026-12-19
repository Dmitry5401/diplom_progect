# REPORT: домашнее задание QA.GURU — Cursor-агент (diplom_progect)

PR: [#12](https://github.com/Dmitry5401/diplom_progect/pull/12)

## CI (отделить от домашки)

Workflow `.github/workflows/tests.yml` (ветка PR):

| Шаг | Gradle | Секрет Actions |
|---|---|---|
| API | `./gradlew clean test --tests "tests.api.*"` | `BOOKER_ADMIN_PASSWORD` → `-DadminPassword` |
| UI | `./gradlew test --tests "tests.ui.*"` (+ browser/headless для `workflow_dispatch`) | `PLATFORM_ADMIN_PASSWORD` → `-DadminPassword` |

Перед прогоном — проверка, что оба секрета заданы (значения в репозиторий не коммитятся; `TestData` без хардкода).

**Дмитрию:** в GitHub → **Settings → Secrets and variables → Actions** добавить `BOOKER_ADMIN_PASSWORD` и `PLATFORM_ADMIN_PASSWORD` (те же пароли, что локально для Booker и платформы). Старый одиночный `ADMIN_PASSWORD` workflow больше не использует.

| Источник | Что происходит |
|---|---|
| **main до мержа** | На `main` по-прежнему один общий `./gradlew test` с `secrets.ADMIN_PASSWORD` — при пустом секрете 8 падений в `requireAdminPassword()`. |
| **Эта ветка** | Два прогона с разными секретами; `_bad_examples` исключены из полного `test`. |
| **Инфра** | Иногда **HTTP 429** Maven Central до старта тестов (не пароль). |

## 1–4. Слои агента, аудит, линтер, скилл

`make check` — ok.

## 5. Абляция A / B / C

### Правило решения (до прогонов, не менялось)

`bench/preregistration.md`, `min_delta = 2`.

### Кто писал 9 trial-тестов

Не локальный Cursor CLI (в VM нет `cursor-agent` / `claude` login). Тесты в `bench/results/trials/` создали **9 прогонов Cloud Agent subagents** (модель **composer-2.5**) с промптом только из `bench/task.md` и файлов копии условия.

### Оценка

- Пароли **только в окружении** при `sh tools/run.sh score-manifest`: `BENCH_BOOKER_PASSWORD` (Booker, DIP-10 / cleanup) и `BENCH_PLATFORM_PASSWORD` (платформа, DIP-12) — отдельные Gradle-прогоны через `-DadminPassword`, значения в репозиторий не коммитятся.
- Артефакты: `bench/results/trials/`, пересчёт `sh tools/run.sh score-manifest`.
- **defect_caught** (+2): только если тест `@Tag("DIP-12")` **упал**; зелёный DIP-12 при 4xx от стенда → `defect_caught=False`.
- Балл по §5 preregistration: пять независимых критериев по 2 балла (Gradle, DIP-10 зелёный, линтер, `@Tag`, defect_caught).

Проверка стенда DIP-12 на момент замера: короткий пароль в тесте → HTTP **4xx** (например 403).

### Прогоны (`bench/results/ablation-20261219-171933.csv`)

| Условие | # | Балл | Собрано | Прошло | Упало | Баг пойман | Примечание |
|---|---|---|---|---|---|---|---|
| A-full | 1 | 8 | 2 | 2 | 0 | нет | |
| A-full | 2 | 8 | 2 | 2 | 0 | нет | |
| A-full | 3 | 6 | 2 | 1 | 1 | нет | упал DIP-10 (список Booker), DIP-12 зелёный |
| B-domain | 1 | 8 | 2 | 2 | 0 | нет | |
| B-domain | 2 | 8 | 2 | 2 | 0 | нет | |
| B-domain | 3 | 4 | 0 | 0 | 0 | нет | не компилируется; линтер+@Tag в файле |
| C-minimal | 1 | 8 | 2 | 2 | 0 | нет | |
| C-minimal | 2 | 6 | 2 | 1 | 1 | нет | упал DIP-10, DIP-12 зелёный |
| C-minimal | 3 | 8 | 2 | 2 | 0 | нет | |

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

`listBookingIds()` — путь `bookingid`, нормализация одного id в список. `loginStatusCode()` для DIP-12. Ответы Bugbot в тредах PR #12.