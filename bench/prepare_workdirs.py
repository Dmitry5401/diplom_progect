#!/usr/bin/env python3
"""Создать копии проекта для каждого условия×повтора; вывести manifest JSON."""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "bench"))
from run_ablation import load_config, build_copy, BENCH  # noqa: E402


def main() -> int:
    config = load_config(BENCH / "ablation.toml")
    run = config["run"]
    names = run["conditions"]
    repeats = run["repeats"]
    manifest = []
    for repeat in range(1, repeats + 1):
        for name in names:
            cond = load_config(BENCH / "conditions" / name / "condition.toml")
            import tempfile

            work = Path(tempfile.mkdtemp(prefix=f"ablation-{name}-{repeat}-"))
            build_copy(cond, work)
            manifest.append(
                {"condition": name, "repeat": repeat, "workdir": str(work)}
            )
    out = BENCH / "results" / "ablation-workdirs.json"
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), "utf-8")
    print(out)
    return 0


if __name__ == "__main__":
    sys.exit(main())