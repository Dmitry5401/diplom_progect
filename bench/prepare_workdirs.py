#!/usr/bin/env python3
"""Создать локальные копии для агентов (gitignore). Артефакты — через trial_artifacts capture."""
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "bench"))
from run_ablation import load_config, build_copy, BENCH  # noqa: E402

WORKDIRS = BENCH / "results" / "workdirs"


def main() -> int:
    config = load_config(BENCH / "ablation.toml")
    run = config["run"]
    names = run["conditions"]
    repeats = run["repeats"]
    if WORKDIRS.exists():
        shutil.rmtree(WORKDIRS)
    WORKDIRS.mkdir(parents=True)
    manifest = []
    for repeat in range(1, repeats + 1):
        for name in names:
            slug = f"{name}-r{repeat}"
            work = WORKDIRS / slug
            build_copy(load_config(BENCH / "conditions" / name / "condition.toml"), work)
            rel = str(work.relative_to(ROOT))
            manifest.append({"condition": name, "repeat": repeat, "workdir": rel})
    out = BENCH / "results" / "ablation-workdirs.local.json"
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", "utf-8")
    print(out)
    print("После агента: python3 bench/trial_artifacts.py capture <workdir> --condition ... --repeat ...")
    return 0


if __name__ == "__main__":
    sys.exit(main())