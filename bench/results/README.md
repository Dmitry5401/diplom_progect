# Результаты абляции

- **CSV:** `ablation-<timestamp>.csv` после `bench/score_manifest.py`.
- **Артефакты прогонов:** `trials/<условие>-r<повтор>/` + `trials/manifest.json` (в репозитории, пересчёт без `/tmp`).
- Локальные копии для агентов: `workdirs/` (в `.gitignore`).

Актуальный вердикт: `ablation-20261219-171556.csv`.  
`ablation-20261219-170345.csv` — без паролей (`collected=0`), не использовать.