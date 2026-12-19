#!/usr/bin/env python3
"""Сохранённые артефакты прогона абляции (в репозитории) и оценка без /tmp.

После агента в локальной копии:
  python3 bench/trial_artifacts.py capture <workdir> --condition A-full --repeat 1

Оценка всех сохранённых прогонов (пароли только в окружении):
  export BENCH_BOOKER_PASSWORD=...
  export BENCH_PLATFORM_PASSWORD=...
  python3 bench/score_manifest.py
"""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import tomllib
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BENCH = ROOT / "bench"
TRIALS = BENCH / "results" / "trials"
MANIFEST = TRIALS / "manifest.json"
TEST_REL = "src/test/java/tests/api/BenchAblationTests.java"


def load_config(path: Path) -> dict:
    with path.open("rb") as fh:
        return tomllib.load(fh)


def trial_dir(condition: str, repeat: int) -> Path:
    return TRIALS / f"{condition}-r{repeat}"


def capture(workdir: Path, condition: str, repeat: int) -> Path:
    workdir = workdir.resolve()
    if not (workdir / TEST_REL).exists():
        raise SystemExit(f"Нет {TEST_REL} в {workdir}")
    dest = trial_dir(condition, repeat)
    if dest.exists():
        shutil.rmtree(dest)
    dest.mkdir(parents=True)
    diff = subprocess.run(
        ["git", "diff", "--name-only", "HEAD"],
        cwd=workdir,
        capture_output=True,
        text=True,
        check=True,
    )
    untracked = subprocess.run(
        ["git", "ls-files", "--others", "--exclude-standard"],
        cwd=workdir,
        capture_output=True,
        text=True,
        check=True,
    )
    rel_paths = sorted(
        {p.strip() for p in diff.stdout.splitlines() + untracked.stdout.splitlines() if p.strip()}
    )
    if TEST_REL not in rel_paths:
        rel_paths.insert(0, TEST_REL)
    for rel in rel_paths:
        src = workdir / rel
        if not src.exists():
            continue
        out = dest / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, out)
    meta = {
        "condition": condition,
        "repeat": repeat,
        "captured_from": str(workdir),
        "files": rel_paths,
    }
    (dest / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2), "utf-8")
    update_manifest(condition, repeat, dest)
    return dest


def update_manifest(condition: str, repeat: int, dest: Path) -> None:
    TRIALS.mkdir(parents=True, exist_ok=True)
    entries: list[dict] = []
    if MANIFEST.exists():
        entries = json.loads(MANIFEST.read_text("utf-8"))
    rel = str(dest.relative_to(ROOT))
    entries = [e for e in entries if not (e["condition"] == condition and e["repeat"] == repeat)]
    entries.append({"condition": condition, "repeat": repeat, "artifact_dir": rel})
    entries.sort(key=lambda e: (e["condition"], e["repeat"]))
    MANIFEST.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n", "utf-8")


def materialize_trial(entry: dict) -> Path:
    from run_ablation import build_copy  # noqa: WPS433

    condition = load_config(BENCH / "conditions" / entry["condition"] / "condition.toml")
    artifact = ROOT / entry["artifact_dir"]
    meta = json.loads((artifact / "meta.json").read_text("utf-8"))
    work = Path(tempfile.mkdtemp(prefix=f"score-{entry['condition']}-r{entry['repeat']}-"))
    build_copy(condition, work)
    for rel in meta["files"]:
        src = artifact / rel
        if src.exists():
            dst = work / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src, dst)
    return work


def score_all(csv_path: Path | None, booker: str, platform: str) -> Path:
    if not MANIFEST.exists():
        raise SystemExit(
            "Нет bench/results/trials/manifest.json — сначала capture артефактов прогонов."
        )
    entries = json.loads(MANIFEST.read_text("utf-8"))
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    out = csv_path or (BENCH / "results" / f"ablation-{stamp}.csv")
    out.parent.mkdir(parents=True, exist_ok=True)
    for entry in entries:
        work = materialize_trial(entry)
        try:
            args = [
                sys.executable,
                str(BENCH / "score.py"),
                TEST_REL,
                "--label",
                entry["condition"],
                "--csv",
                str(out),
                "--booker-password",
                booker,
                "--platform-password",
                platform,
            ]
            subprocess.run(args, cwd=work, check=False)
        finally:
            shutil.rmtree(work, ignore_errors=True)
    return out


def main() -> int:
    parser = argparse.ArgumentParser(description="Артефакты прогонов абляции")
    sub = parser.add_subparsers(dest="cmd", required=True)
    cap = sub.add_parser("capture", help="сохранить файлы прогона в bench/results/trials/")
    cap.add_argument("workdir", type=Path)
    cap.add_argument("--condition", required=True)
    cap.add_argument("--repeat", type=int, required=True)
    args = parser.parse_args()
    if args.cmd == "capture":
        dest = capture(args.workdir, args.condition, args.repeat)
        print(dest)
    return 0


if __name__ == "__main__":
    sys.exit(main())