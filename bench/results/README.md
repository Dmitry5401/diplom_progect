# Результаты абляции

- **CSV:** `ablation-<timestamp>.csv` после `bench/score_manifest.py`.
- **Артефакты прогонов:** `trials/<условие>-r<повтор>/` + `trials/manifest.json` (в репозитории, пересчёт без `/tmp`).
- Локальные копии для агентов: `workdirs/` (в `.gitignore`).

Старый `ablation-20261219-170345.csv` — замер без паролей (`collected=0`), не использовать для вердикта.