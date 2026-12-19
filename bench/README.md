# bench: абляция текста для агента (diplom_progect)

Задача: `task.md` (DIP-10, DIP-12 в `BenchAblationTests.java`). Условия: `conditions/*/condition.toml`.

## Прогон и оценка

1. `sh tools/run.sh prepare-workdirs` — локальные копии в `bench/results/workdirs/` (в `.gitignore`).
2. Агент выполняет задачу **только по тексту между `---` в `bench/task.md`** в каждой копии (Cursor/Grok Build или `sh tools/run.sh ablation` при настроенном CLI).
3. После каждого прогона сохранить артефакты в репозиторий (без полной копии Gradle-проекта):

```bash
sh tools/run.sh trial-artifacts capture bench/results/workdirs/A-full-r1 \
  --condition A-full --repeat 1
```

Повторить для всех 9 условий×повторов → `bench/results/trials/manifest.json`.

4. Оценка (пароли **не коммитить**, только env):

```bash
export BENCH_BOOKER_PASSWORD='…'    # Restful Booker, -DadminPassword для DIP-10
export BENCH_PLATFORM_PASSWORD='…'  # платформа, -DadminPassword для DIP-12
sh tools/run.sh score-manifest
sh tools/run.sh report bench/results/ablation-<timestamp>.csv
```

`sh tools/run.sh ablation` вызывает `bench/ablation_agent_command.sh` (cursor-agent / claude / npx claude-code). Без логина CLI — см. `bench/results/cli-probe-*.log`.
