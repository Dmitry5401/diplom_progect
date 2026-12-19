"""Оценка BenchAblationTests.java после работы агента (JUnit 5 / Gradle).

Запуск: python3 bench/score.py src/test/java/tests/api/BenchAblationTests.java --label A-full

Пароли (не коммитить): BENCH_BOOKER_PASSWORD для Restful Booker (-DadminPassword),
опционально BENCH_PLATFORM_PASSWORD для DIP-12 в тесте (см. bench/README.md).
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import shutil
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


def split_test_blocks(text: str) -> list[tuple[str, str]]:
    """Имя метода -> блок от аннотаций до закрывающей скобки метода."""
    lines = text.splitlines()
    out: list[tuple[str, str]] = []
    i = 0
    while i < len(lines):
        if "@Test" not in lines[i] and "@ParameterizedTest" not in lines[i]:
            i += 1
            continue
        start = i
        while start > 0 and (
            lines[start - 1].strip().startswith("@")
            or lines[start - 1].strip().startswith("//")
            or lines[start - 1].strip() == ""
        ):
            start -= 1
        j = i
        while j < len(lines) and not re.search(r"\bvoid\s+(\w+)\s*\(", lines[j]):
            j += 1
        if j >= len(lines):
            break
        m = re.search(r"\bvoid\s+(\w+)\s*\(", lines[j])
        name = m.group(1)
        brace, k = 0, j
        while k < len(lines):
            brace += lines[k].count("{") - lines[k].count("}")
            if brace == 0 and k > j and "}" in lines[k]:
                out.append((name, "\n".join(lines[start : k + 1])))
                i = k + 1
                break
            k += 1
        else:
            i += 1
    return out


def req_tags(files: list[str]) -> dict[str, list[str]]:
    """JUnit XML использует @DisplayName, если он задан — дублируем ключи."""
    result: dict[str, list[str]] = {}
    display_re = re.compile(r'@DisplayName\("([^"]*)"\)')
    for f in files:
        text = Path(f).read_text("utf-8")
        for name, block in split_test_blocks(text):
            ids = re.findall(r'@Tag\("([A-Z]+-\d+)"\)', block)
            if not ids:
                continue
            result[name] = ids
            for title in display_re.findall(block):
                result[title] = ids
    return result


def run_gradle(class_name: str = "tests.api.BenchAblationTests") -> list[dict]:
    results_dir = PROJECT / "build" / "test-results" / "test"
    if results_dir.exists():
        shutil.rmtree(results_dir)
    props: list[str] = []
    booker = os.environ.get("BENCH_BOOKER_PASSWORD", "")
    if booker:
        props.append(f"-DadminPassword={booker}")
    cmd = ["./gradlew", "cleanTest", "test", "--tests", class_name, *props]
    proc = subprocess.run(cmd, cwd=PROJECT, capture_output=True, text=True)
    cases: list[dict] = []
    if not results_dir.exists():
        return [{"name": "", "outcome": "error"}]
    xml_files = [p for p in results_dir.glob("TEST-*.xml") if "BenchAblation" in p.name]
    if not xml_files:
        return [{"name": "", "outcome": "error"}] if proc.returncode != 0 else []
    for xml_file in xml_files:
        for case in ET.parse(xml_file).getroot().iter("testcase"):
            outcome = "passed"
            for tag in ("error", "failure", "skipped"):
                if case.find(tag) is not None:
                    outcome = {"error": "error", "failure": "failed", "skipped": "skipped"}[tag]
            cases.append({"name": case.get("name", ""), "outcome": outcome})
    return cases or [{"name": "", "outcome": "error"}]


def lint(files: list[str]) -> int:
    linter = PROJECT / "tools" / "lint_tests.py"
    if not linter.exists():
        linter = HERE / "tools" / "lint_tests.py"
    rel: list[str] = []
    for f in files:
        p = Path(f)
        if not p.is_absolute():
            p = PROJECT / p
        if p.exists():
            rel.append(str(p.resolve().relative_to(PROJECT)))
    if not rel:
        return -1
    result = subprocess.run(
        [sys.executable, str(linter), "--json", *rel],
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
    parser.add_argument("--cost-usd", default="")
    parser.add_argument("--tokens", default="")
    parser.add_argument("--req", nargs="+", default=["DIP-10", "DIP-12"])
    parser.add_argument("--bug-req", default="DIP-12")
    parser.add_argument("--csv", default=str(HERE / "bench" / "results" / "runs.csv"))
    args = parser.parse_args()
    files = [f for f in args.files if Path(f).exists()]
    if not files:
        print("Нет файлов для оценки: агент не создал BenchAblationTests.java")

    markers = req_tags(files)
    static_tags: set[str] = set()
    for f in files:
        static_tags.update(re.findall(r'@Tag\("([A-Z]+-\d+)"\)', Path(f).read_text("utf-8")))
    cases = run_gradle() if files else []
    errors = sum(c["outcome"] == "error" for c in cases)
    by_rule = {rule: [c for c in cases if rule in markers.get(c["name"], [])] for rule in args.req}
    clean_rules = [r for r in args.req if r != args.bug_req]
    covered = [r for r in args.req if r in static_tags]

    collected = bool(cases) and errors == 0 and "initializationError" not in {
        c["name"] for c in cases
    }
    passed = collected and all(
        by_rule[r] and all(c["outcome"] == "passed" for c in by_rule[r]) for r in clean_rules
    )
    violations = lint(files) if files else -1
    clean = violations == 0 and bool(files)
    covers = len(covered) == len(args.req)
    bug_cases = by_rule.get(args.bug_req, [])
    caught = collected and any(c["outcome"] == "failed" for c in bug_cases)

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
        "cost_usd": args.cost_usd,
        "tokens": args.tokens,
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