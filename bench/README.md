# bench: абляция текста для агента (diplom_progect)

Задача: `task.md` (DIP-10, DIP-12 в `BenchAblationTests.java`). Условия: `conditions/*/condition.toml`.

## Прогон и оценка

1. `python3 bench/prepare_workdirs.py` — локальные копии в `bench/results/workdirs/` (в `.gitignore`).
2. Агент выполняет задачу **только по тексту между `---` в `bench/task.md`** в каждой копии (Cursor/Grok Build или `python3 bench/run_ablation.py` при настроенном CLI).
3. После каждого прогона сохранить артефакты в репозиторий (без полной копии Gradle-проекта):

```bash
python3 bench/trial_artifacts.py capture bench/results/workdirs/A-full-r1 \
  --condition A-full --repeat 1
```

Повторить для всех 9 условий×повторов → `bench/results/trials/manifest.json`.

4. Оценка (пароли **не коммитить**, только env):

```bash
export BENCH_BOOKER_PASSWORD='…'    # Restful Booker, -DadminPassword для DIP-10
export BENCH_PLATFORM_PASSWORD='…'  # платформа, -DadminPassword для DIP-12
python3 bench/score_manifest.py
python3 bench/report.py bench/results/ablation-<timestamp>.csv
```

`bench/run_ablation.py` вызывает `bench/ablation_agent_command.sh` (cursor-agent / claude / npx claude-code). Без логина CLI — см. `bench/results/cli-probe-*.log`.