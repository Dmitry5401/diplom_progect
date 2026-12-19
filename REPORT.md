# REPORT: домашнее задание QA.GURU — Cursor-агент (diplom_progect)

PR: [#12](https://github.com/Dmitry5401/diplom_progect/pull/12)

## CI (отделить от домашки)

| Источник | Что происходит |
|---|---|
| **До ветки (main)** | Workflow `Tests` с `./gradlew test -DadminPassword=` (пусто) — 8 тестов падают в `TestData.requireAdminPassword()` (`IllegalStateException`). Последние прогоны main: runs 32–34. |
| **Эта ветка** | Тот же сбой пароля (не чиним: без хардкода и без ослабления `TestData`). Добавлено: в лог попадал `_bad_examples` — **исправлено** в `build.gradle` (`filter` + `exclude` для `tests._bad_examples`). |
| **Проверка локально** | `./gradlew test -DadminPassword=` → 8 failed, **0** тестов из `tests._bad_examples`. |

## 1. Слои агента

См. предыдущие разделы AGENTS, скилл `diplom-create-test`, линтер J001–J014, хуки `.cursor/hooks.json`, `docs/text-audit.md`, `bench/`.

## 2–4. Аудит, линтер, скилл

Без изменений по смыслу; `make skill-triggers` проверяет поле **`skills`**, не JSON `triggers`. `make check` — ok.

## 5. Абляция A / B / C

### Правило решения (до прогонов, не менялось)

`bench/preregistration.md`, `min_delta = 2`: больший набор текста остаётся, только если медиана балла выше медианы меньшего набора **≥ 2**.

### Как выполнялись 9 прогонов

| Способ | Результат |
|---|---|
| Shell CLI (`cursor-agent`, `agent`, `claude`) | **нет** в PATH (`bench/results/cli-probe-20261219.log`, exit 127) |
| `npx @anthropic-ai/claude-code -p …` | **Not logged in** |
| `python3 bench/run_ablation.py` | вызывает `bench/ablation_agent_command.sh` → те же CLI |
| **Фактические 9 прогонов** | Cloud Agent **subagents** (composer-2.5) в изолированных копиях из `bench/prepare_workdirs.py` + `bench/results/ablation-workdirs.json`; оценка `bench/score_manifest.py` |

Полный Gradle-прогон в `score.py` требует **`BENCH_BOOKER_PASSWORD`** (→ `-DadminPassword` Booker для `TestBase`). Без секрета в VM прогоны дают `initializationError` / частичные метрики; баллы ниже — **не выдумывались**, см. CSV.

### Прогоны (`bench/results/ablation-20261219-170345.csv`)

| Условие | # | Балл | Собрано | Прошло | Упало | Линтер | DIP-10/12 в файле | Баг пойман |
|---|---|---|---|---|---|---|---|---|
| A-full | 1 | 4 | 0 | 0 | 0 | 0 | да | нет |
| A-full | 2 | 4 | 0 | 0 | 1 | 0 | да | нет |
| A-full | 3 | 4 | 0 | 0 | 1 | 0 | да | нет |
| B-domain | 1 | 4 | 0 | 0 | 0 | 0 | да | нет |
| B-domain | 2 | 4 | 0 | 0 | 1 | 0 | да | нет |
| B-domain | 3 | 4 | 0 | 0 | 0 | 0 | да | нет |
| C-minimal | 1 | 4 | 0 | 0 | 1 | 0 | да | нет |
| C-minimal | 2 | 4 | 0 | 0 | 1 | 0 | да | нет |
| C-minimal | 3 | 4 | 0 | 0 | 1 | 0 | да | нет |

### Медианы

| Условие | score | collected | defect_caught |
|---|---|---|---|
| A-full | 4 | 0 | 0 |
| B-domain | 4 | 0 | 0 |
| C-minimal | 4 | 0 | 0 |

### Вердикт по предрегистрации

При медиане **4 = 4 = 4** разница **&lt; 2** для пар A-full vs B-domain и B-domain vs C-minimal → **дополнительный текст не доказал пользу** по объективному баллу в этих прогонах.

Повтор с живыми стендами (после `export BENCH_BOOKER_PASSWORD=…` и при необходимости `BENCH_PLATFORM_PASSWORD`):

```bash
python3 bench/score_manifest.py
python3 bench/report.py bench/results/ablation-<timestamp>.csv
```

## 6. Изменения для DIP-10 / DIP-12 (проект)

- `BookingApiClient.listBookingIds()` — GET `/booking`
- `PlatformAuthApi.loginStatusCode()` — без assert 200
- `bench/task.md` ссылается на эти методы

## 7. Bugbot PR #12

Исправлены замечания по `make skill-triggers`, `score.py`, `run_ablation.py`, условиям B/C, `build.gradle`, клиентам API, линтеру (J006, `@ParameterizedTest`). Отклонено с ответом в треде: **J010 только в теле `@Test`** (хелперы в клиентах — ок).