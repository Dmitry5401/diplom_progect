# Cursor (Grok Build) — diplom_progect

**Подхватывается само:** корневой и вложенные `AGENTS.md`; скиллы из `.agents/skills` и симлинка `.cursor/skills`.

**Хуки:** `.cursor/hooks.json` — `beforeShellExecution` → `sh tools/run.sh guard-git`, `afterFileEdit` → `sh tools/run.sh lint-on-write`.

**Проверка:** `make check`; в чате — «какие правила и скиллы видишь?»; скилл — запросы «напиши API-тест …» / «добавь автотест на DIP …» (`make skill-triggers`).

Подробности формата: [compatibility в шаблоне](https://github.com/Dmitry5401/qaguru-ai-autotests-template/blob/main/docs/connect/cursor.md).
