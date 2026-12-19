#!/usr/bin/env python3
"""Заглушка для bench/run_ablation.py: интерактивный Cursor не вызывается из Cloud VM."""
import sys

if __name__ == "__main__":
    print(
        "Абляция с агентом Cursor/Grok Build не запущена автоматически.\n"
        "Сделайте вручную 3×3 прогона по bench/README.md и bench/preregistration.md.\n"
        "Промпт задачи:\n",
        file=sys.stderr,
    )
    if len(sys.argv) > 1:
        print(sys.argv[1], file=sys.stderr)
    sys.exit(3)