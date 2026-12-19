# Аудит текста для агента (diplom_progect)

Методика — как в [шаблоне QA.GURU](https://github.com/Dmitry5401/qaguru-ai-autotests-template/blob/main/docs/text-audit.md): три корзины, линтер, абляция.

## Три корзины

| Корзина | Действие | Пример в этом репозитории |
|---|---|---|
| **Повторяет код** | удалить | «запросы через `BookingApiClient`, шаги `@Step`» — видно в `src/test/java/api/` |
| **Проверяется автоматически** | линтер / trace | «нет `given()` в тесте» → **J010** в `tools/lint_tests.py`; покрытие DIP → `make trace` |
| **Суждение** | оставить кратко | R1–R5 в `src/test/java/tests/AGENTS.md` (ожидание из требования, один сценарий) |

## Разметка утверждений из AGENTS.md

| Утверждение | Корзина | Где живёт |
|---|---|---|
| Команды Gradle и `-DadminPassword` | повторяет README | оставлено в корневом AGENTS.md для агента (короткая таблица) |
| HTTP только через клиенты, не `given()` в тесте | проверяется | **J010** (+ пример `_bad_examples/BadLintExamplesTest.java`) |
| `@Tag("DIP-x")`, формат `@DisplayName` | проверяется | J004, J009, J011 |
| Нет `Thread.sleep` | проверяется | J001 |
| Ожидание из `specs/requirements.md`, не подгонять под стенд | суждение | R1 |
| Page Object / API для UI данных | суждение (+ UI AGENTS) | R4, `tests/ui/AGENTS.md` |
| Не делать git commit/push | проверяется | `tools/hooks/guard_git.py`, `.cursor/hooks.json` |
| Скилл с триггерами и «НЕ используй для» | проверяется | `make skills`, `make skill-triggers` |

Инвентаризация размеров: `make audit`.

## Абляция

Предрегистрация: `bench/preregistration.md`. Прогоны: `bench/README.md` (ручной Cursor) или `python3 bench/run_ablation.py` при настроенном CLI-агенте.