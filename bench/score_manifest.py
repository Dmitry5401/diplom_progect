#!/usr/bin/env python3
"""Оценить сохранённые артефакты из bench/results/trials/manifest.json.

Пароли только в окружении (не коммитить):
  export BENCH_BOOKER_PASSWORD=...   # Restful Booker (-DadminPassword для DIP-10)
  export BENCH_PLATFORM_PASSWORD=... # платформа (-DadminPassword для DIP-12)
"""
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "bench"))

from trial_artifacts import score_all  # noqa: E402


def main() -> int:
    booker = os.environ.get("BENCH_BOOKER_PASSWORD", "")
    platform = os.environ.get("BENCH_PLATFORM_PASSWORD", "")
    if not booker or not platform:
        print(
            "Задайте BENCH_BOOKER_PASSWORD и BENCH_PLATFORM_PASSWORD в окружении "
            "(не коммитить).",
            file=sys.stderr,
        )
        return 2
    csv_path = score_all(None, booker, platform)
    print(csv_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())