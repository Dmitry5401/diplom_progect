# REPORT: домашнее задание QA.GURU — Cursor-агент (diplom_progect)

Репозиторий: [Dmitry5401/diplom_progect](https://github.com/Dmitry5401/diplom_progect). Шаблон задания: [qaguru-ai-autotests-template](https://github.com/Dmitry5401/qaguru-ai-autotests-template).

## 1. Слои агента

| Слой | Файлы | Назначение |
|---|---|---|
| Правила | `AGENTS.md`, `src/test/java/tests/AGENTS.md`, `src/test/java/tests/ui/AGENTS.md` | команды, границы, суждения R1–R5 |
| Скилл | `.agents/skills/diplom-create-test/`, симлинк `.cursor/skills` | процедура нового теста по DIP-x |
| Линтер | `tools/lint_tests.py` (J001–J014) | детерминированные правила; **J010** = HTTP только через клиенты |
| Хуки | `.cursor/hooks.json` → `tools/hooks/guard_git.py`, `lint_on_write.py` | запрет git write, линтер после правки теста |
| Спеки | `specs/constitution.md`, `specs/requirements.md` | DIP-x для trace и bench |
| Абляция | `bench/` | A-full / B-domain / C-minimal, задача DIP-10 и DIP-12 |

Подключение Cursor: `docs/connect/cursor.md`.

## 2. Текстовый аудит (три корзины)

| Утверждение | Корзина | Действие |
|---|---|---|
| «Клиенты в `api/`, Page Object в `pages/`» | повторяет код | убрано из длинных правил; остаётся ссылка в AGENTS |
| «Нет `given()` / `RestAssured` в теле теста» | проверяется | **J010**, убрано из прозы |
| «Нет sleep, маркер DIP, формат DisplayName» | проверяется | J001, J004, J009, J011 |
| «Ожидание из requirements, не подгонять» | суждение | R1 в `tests/AGENTS.md` |
| «Один тест — одно поведение» | суждение | R2 |
| «Свои данные и уборка» | суждение (+ J013) | R3 |
| «Проверять суть после 200» | суждение | R4 |

Полная таблица: `docs/text-audit.md`. Инвентаризация: `make audit`.

## 3. Правило → линтер и плохой пример

| Было (текст) | Стало | Пример |
|---|---|---|
| «Запросы только через `ApiClient` / клиенты платформы» (`tests/AGENTS.md`, слой API) | **J010** | `src/test/java/tests/_bad_examples/BadLintExamplesTest.java` |

**Команда:**

```bash
python3 tools/lint_tests.py src/test/java/tests/_bad_examples/BadLintExamplesTest.java
```

**Результат (фрагмент):** нарушение J010 на методе `testDirectGivenInTest` (`given()` в тесте). Самопроверка: `make lint` / `--expect`.

## 4. Скилл `diplom-create-test`

| Проверка | Фраза | Ожидание | Как проверено |
|---|---|---|---|
| Триггер 1 | «напиши API-тест на DIP-10» | скилл `diplom-create-test` | `make skill-triggers`, `tools/skill_prompt_match.py` |
| Триггер 2 | «добавь автотест на DIP-12» | тот же скилл | то же |
| Чужая фраза | «обнови README проекта» | скилл **не** выбирается | `assert skills == []` в `make skill-triggers` |

Формат скилла: `make skills` (`tools/check_skills.py`).

## 5. Абляция A / B / C

### Правило решения (до прогонов)

Из `bench/preregistration.md` и `bench/ablation.toml` (`min_delta = 2`):

> Оставляю больший набор текста, только если медиана балла 0–10 выше медианы меньшего набора хотя бы на **2**. Иначе лишний текст убираю или перевожу в проверки.

Метрики считает `bench/score.py` (Gradle + линтер + `@Tag` + дефект DIP-12).

### Прогоны

| Условие | Прогон | Балл | Собрано | Линтер | DIP-10/12 | Баг DIP-12 | Статус |
|---|---|---|---|---|---|---|---|
| A-full | 1–3 | — | — | — | — | — | **не выполнялось** (нет интерактивного Cursor в Cloud Agent) |
| B-domain | 1–3 | — | — | — | — | — | **не выполнялось** |
| C-minimal | 1–3 | — | — | — | — | — | **не выполнялось** |

`python3 bench/run_ablation.py` в этой среде завершается заглушкой `bench/manual_ablation_placeholder.py`.

### Что сделать Дмитрию

1. Прочитать `bench/preregistration.md` (правило уже зафиксировано).
2. `python3 bench/run_ablation.py --dry-run` — план копий по условиям.
3. Для каждого условия × 3 повтора: новый чат Grok Build → текст из `bench/task.md` → сохранить `BenchAblationTests.java`.
4. Оценка каждого прогона:  
   `export BENCH_ADMIN_PASSWORD='пароль платформы'`  
   `python3 bench/score.py src/test/java/tests/api/BenchAblationTests.java --label A-full --csv bench/results/ablation-<дата>.csv`
5. Таблица и вердикт: `python3 bench/report.py bench/results/ablation-<дата>.csv` — перенести медианы в этот раздел.

План эксперимента без запусков: `make ablation-dry-run`.

## 6. Команды приёмки

| Проверка | Команда |
|---|---|
| Линтер + скиллы + триггеры | `make check` |
| Покрытие DIP (DIP-10/12 непокрыты намеренно) | `make trace` |
| Аудит токенов | `make audit` |

## 7. Итог

Инфраструктура Cursor-агента для Java-проекта добавлена по layout шаблона; абляция подготовлена и **прогоны агента не фабриковались** — их нужно выполнить локально в Grok Build по `bench/README.md`.