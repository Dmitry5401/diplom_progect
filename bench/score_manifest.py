#!/usr/bin/env python3
"""Оценить все прогоны из bench/results/ablation-workdirs.json в один CSV."""
import json
import os
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = ROOT / "bench" / "results" / "ablation-workdirs.json"


def main() -> int:
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    csv_path = ROOT / "bench" / "results" / f"ablation-{stamp}.csv"
    if not MANIFEST.exists():
        print("Сначала: python3 bench/prepare_workdirs.py", file=sys.stderr)
        return 2
    manifest = json.loads(MANIFEST.read_text("utf-8"))
    for item in manifest:
        work = Path(item["workdir"])
        test = work / "src/test/java/tests/api/BenchAblationTests.java"
        args = [
            sys.executable,
            str(ROOT / "bench" / "score.py"),
            str(test.relative_to(work)) if test.exists() else "src/test/java/tests/api/BenchAblationTests.java",
            "--label",
            item["condition"],
            "--csv",
            str(csv_path),
            "--duration-s",
            "0",
        ]
        subprocess.run(args, cwd=work, env=os.environ.copy(), check=False)
    print(csv_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())