# Cursor (Grok Build) — diplom_progect

**Подхватывается само:** корневой и вложенные `AGENTS.md`; скиллы из `.agents/skills` и симлинка `.cursor/skills`.

**Хуки:** `.cursor/hooks.json` — `beforeShellExecution` → `tools/hooks/guard_git.py`, `afterFileEdit` → `tools/hooks/lint_on_write.py`.

**Проверка:** `make check`; в чате — «какие правила и скиллы видишь?»; скилл — запросы «напиши API-тест …» / «добавь автотест на DIP …» (`make skill-triggers`).

Подробности формата: [compatibility в шаблоне](https://github.com/Dmitry5401/qaguru-ai-autotests-template/blob/main/docs/connect/cursor.md).