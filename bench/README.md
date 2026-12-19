# bench: абляция текста для агента (diplom_progect)

Задача: `task.md` (DIP-10, DIP-12 в `BenchAblationTests.java`). Условия: `conditions/*/condition.toml`.

## Ручной протокол (Cursor / Grok Build)

1. Заполните `preregistration.md` (правило решения уже зафиксировано).
2. Для каждого условия A-full, B-domain, C-minimal и 3 повторов:
   - соберите копию или переключите набор файлов по `condition.toml` (или `python3 bench/run_ablation.py --dry-run`);
   - в **новом чате** агента вставьте текст из `task.md` между `---`;
   - после ответа оцените:  
     `python3 bench/score.py src/test/java/tests/api/BenchAblationTests.java --label A-full --csv bench/results/ablation-manual.csv`  
     (для DIP-12 задайте `BENCH_ADMIN_PASSWORD` паролем платформы).
3. Отчёт: `python3 bench/report.py bench/results/ablation-manual.csv`.

Автозапуск `python3 bench/run_ablation.py` в Cloud Agent вызывает заглушку `manual_ablation_placeholder.py`.