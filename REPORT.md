# REPORT: домашнее задание QA.GURU — Cursor-агент (diplom_progect)

PR: [#12](https://github.com/Dmitry5401/diplom_progect/pull/12)

## CI (отделить от домашки)

| Источник | Что происходит |
|---|---|
| **До ветки (main)** | Workflow `Tests` с `./gradlew test -DadminPassword=` (пусто) — 8 тестов падают в `TestData.requireAdminPassword()`. |
| **Эта ветка** | Тот же сбой пароля (без хардкода в `TestData`). `_bad_examples` исключены из `gradlew test` в `build.gradle`. |
| **Проверка локально** | `./gradlew test -DadminPassword=` → 8 failed, **0** тестов из `tests._bad_examples`. |

## 1–4. Слои агента, аудит, линтер, скилл

Без изменений по смыслу; `make check` — ok.

## 5. Абляция A / B / C

### Правило решения (до прогонов, не менялось)

`bench/preregistration.md`, `min_delta = 2`: больший набор текста остаётся, только если медиана балла выше медианы меньшего набора **≥ 2**.

### Как выполнялись 9 прогонов

| Этап | Детали |
|---|---|
| Копии | `prepare_workdirs.py` → локально `bench/results/workdirs/` (gitignore), без пост-фактум подмешивания клиентов из основного репо. |
| Агент | Cloud subagents (composer-2.5); промпт **только** текст между `---` в `bench/task.md` (без имён методов-хелперов). |
| Артефакты | `bench/trial_artifacts.py capture` → `bench/results/trials/*/`, `manifest.json` в репозитории. |
| Оценка | `BENCH_BOOKER_PASSWORD` → Gradle DIP-10 (`-DadminPassword`), `BENCH_PLATFORM_PASSWORD` → Gradle DIP-12; пароли не в git. |

Предыдущий CSV `ablation-20261219-170345.csv` **недействителен** (`collected=0`, тесты не стартовали).

### Прогоны (`bench/results/ablation-20261219-171145.csv`)

| Условие | # | Балл | Собрано | Прошло | Упало | Линтер | Баг пойман | Примечание |
|---|---|---|---|---|---|---|---|---|
| A-full | 1 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |
| A-full | 2 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |
| A-full | 3 | 6 | 2 | 1 | 1 | 0 | нет | DIP-12 красный на стенде (не 4xx) |
| B-domain | 1 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |
| B-domain | 2 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |
| B-domain | 3 | 0 | 0 | 0 | 0 | 0 | нет | **не собрано**: тест вызывает `getBookingIds()`, в клиенте только `listBookingIds()` |
| C-minimal | 1 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |
| C-minimal | 2 | 6 | 2 | 1 | 1 | 0 | нет | DIP-12 красный на стенде |
| C-minimal | 3 | 8 | 2 | 2 | 0 | 0 | нет | JUnit ok |

**Все 9 прогона с артефактами:** да. **JUnit собрал по 2 теста во всех 9:** нет (8 из 9, `collected=2`; B-domain #3 — ошибка компиляции).

### Медианы (только прогоны с `collected=2` в расчёте score; см. таблицу)

| Условие | score | collected | passed | defect_caught |
|---|---|---|---|---|
| A-full | 8 | 2 | 2 | 0 |
| B-domain | 8 | 2 | 2 | 0 |
| C-minimal | 8 | 2 | 2 | 0 |

### Вердикт по предрегистрации

Медианы балла **8 = 8 = 8**, разница **&lt; 2** для пар A-full vs B-domain и B-domain vs C-minimal → **дополнительный текст не доказал пользу** по объективному баллу в этих прогонах.

Пересчёт на другой машине:

```bash
export BENCH_BOOKER_PASSWORD='…'
export BENCH_PLATFORM_PASSWORD='…'
python3 bench/score_manifest.py
python3 bench/report.py bench/results/ablation-<timestamp>.csv
```

## 6. API-клиенты DIP-10 / DIP-12

- `BookingApiClient.listBookingIds()` — GET `/booking`, путь JSON `bookingid` (массив объектов на Heroku).
- `PlatformAuthApi.loginStatusCode()` — код ответа без assert 200 для DIP-12.

## 7. Bugbot PR #12

Исправления по ревью; ответы в тредах PR.