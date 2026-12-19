"""Оценка BenchAblationTests.java после работы агента (JUnit 5 / Gradle).

Запуск: python3 bench/score.py src/test/java/tests/api/BenchAblationTests.java --label A-full
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
PROJECT = Path.cwd()


def git(*args: str) -> str:
    if not (PROJECT / ".git").exists():
        return ""
    result = subprocess.run(["git", *args], capture_output=True, text=True, cwd=PROJECT)
    return result.stdout.strip()


def req_tags(files: list[str]) -> dict[str, list[str]]:
    result: dict[str, list[str]] = {}
    for f in files:
        text = Path(f).read_text("utf-8")
        methods = re.findall(r"void\s+(\w+)\s*\([^)]*\)\s*\{", text)
        for method in methods:
            block_m = re.search(
                rf"@Tag\(\"([A-Z]+-\d+)\"\)[\s\S]*?void\s+{re.escape(method)}\s*\(",
                text,
            )
            ids = re.findall(r'@Tag\("([A-Z]+-\d+)"\)', block_m.group(0) if block_m else "")
            if ids:
                result[method] = ids
    return result


def run_gradle(class_name: str = "tests.api.BenchAblationTests") -> list[dict]:
    props: list[str] = []
    if pw := os.environ.get("BENCH_ADMIN_PASSWORD", ""):
        props.append(f"-DadminPassword={pw}")
    cmd = ["./gradlew", "test", "--tests", class_name, *props]
    subprocess.run(cmd, cwd=PROJECT, capture_output=True, text=True)
    results_dir = PROJECT / "build" / "test-results" / "test"
    cases: list[dict] = []
    if not results_dir.exists():
        return [{"name": "", "outcome": "error"}]
    for xml_file in results_dir.glob("TEST-*.xml"):
        if "BenchAblation" not in xml_file.name:
            continue
        for case in ET.parse(xml_file).getroot().iter("testcase"):
            outcome = "passed"
            for tag in ("error", "failure", "skipped"):
                if case.find(tag) is not None:
                    outcome = {"error": "error", "failure": "failed", "skipped": "skipped"}[tag]
            cases.append({"name": case.get("name", ""), "outcome": outcome})
    return cases or [{"name": "", "outcome": "error"}]


def lint(files: list[str]) -> int:
    result = subprocess.run(
        [sys.executable, str(HERE / "tools" / "lint_tests.py"), "--json", *files],
        capture_output=True,
        text=True,
        cwd=PROJECT,
    )
    try:
        return len(json.loads(result.stdout)["violations"])
    except (json.JSONDecodeError, KeyError):
        return -1


def main() -> int:
    parser = argparse.ArgumentParser(description="Замер результата агента (Java)")
    parser.add_argument("files", nargs="+")
    parser.add_argument("--label", default="")
    parser.add_argument("--duration-s", default="")
    parser.add_argument("--req", nargs="+", default=["DIP-10", "DIP-12"])
    parser.add_argument("--bug-req", default="DIP-12")
    parser.add_argument("--csv", default=str(HERE / "bench" / "results" / "runs.csv"))
    args = parser.parse_args()
    files = [f for f in args.files if Path(f).exists()]
    if not files:
        print("Нет файлов для оценки: агент не создал BenchAblationTests.java")

    markers = req_tags(files)
    cases = run_gradle() if files else []
    errors = sum(c["outcome"] == "error" for c in cases)
    by_rule = {rule: [c for c in cases if rule in markers.get(c["name"], [])] for rule in args.req}
    clean_rules = [r for r in args.req if r != args.bug_req]
    covered = [r for r in args.req if by_rule[r]]

    collected = bool(cases) and errors == 0
    passed = collected and all(
        by_rule[r] and all(c["outcome"] == "passed" for c in by_rule[r]) for r in clean_rules
    )
    violations = lint(files) if files else -1
    clean = collected and violations == 0
    covers = len(covered) == len(args.req)
    caught = collected and any(c["outcome"] == "failed" for c in by_rule.get(args.bug_req, []))

    row = {
        "time": datetime.now().isoformat(timespec="seconds"),
        "label": args.label,
        "commit": git("describe", "--tags", "--always", "--dirty"),
        "collected": len(cases) if collected else 0,
        "collect_errors": errors,
        "passed": sum(c["outcome"] == "passed" for c in cases),
        "failed": sum(c["outcome"] == "failed" for c in cases),
        "lint_violations": violations,
        "req_covered": " ".join(covered),
        "req_target": " ".join(args.req),
        "defect_caught": caught,
        "score": 2 * sum([collected, passed, clean, covers, caught]),
        "cost_usd": "",
        "tokens": "",
        "duration_s": args.duration_s,
        "files": " ".join(files),
    }
    out = Path(args.csv)
    out.parent.mkdir(parents=True, exist_ok=True)
    new = not out.exists()
    with out.open("a", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=list(row))
        if new:
            writer.writeheader()
        writer.writerow(row)
    for key, value in row.items():
        print(f"{key:16} {value}")
    print(f"Записано в {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())