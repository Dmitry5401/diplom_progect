# bench: абляция текста для агента (diplom_progect)

Задача: `task.md` (DIP-10, DIP-12 в `BenchAblationTests.java`). Условия: `conditions/*/condition.toml`.

## Прогон и оценка

1. `python3 bench/prepare_workdirs.py` — копии по условиям.
2. Агент выполняет задачу из `task.md` в каждой копии (Cursor/Grok Build или `python3 bench/run_ablation.py` при настроенном CLI).
3. Оценка:

```bash
export BENCH_BOOKER_PASSWORD='пароль Restful Booker'   # -DadminPassword для TestBase
export BENCH_PLATFORM_PASSWORD='пароль платформы'      # если DIP-12 логинит админку в тесте
python3 bench/score_manifest.py
python3 bench/report.py bench/results/ablation-<timestamp>.csv
```

`bench/run_ablation.py` вызывает `bench/ablation_agent_command.sh` (cursor-agent / claude / npx claude-code). Без логина CLI — см. `bench/results/cli-probe-*.log`.