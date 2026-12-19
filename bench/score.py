"""Оценка BenchAblationTests.java (JUnit 5 / Gradle).

DIP-10 и DIP-12 гоняются отдельно: Booker и платформа используют один `-DadminPassword`,
но пароли разные — передайте через аргументы (или env только на время вызова, не в репо):

  --booker-password   Restful Booker (DIP-10, cleanup TestBase)
  --platform-password automationintesting.online (DIP-12)

Запуск:
  python3 bench/score.py src/test/java/tests/api/BenchAblationTests.java --label A-full \\
    --booker-password '***' --platform-password '***'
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
CLASS = "tests.api.BenchAblationTests"


def git(*args: str) -> str:
    if not (PROJECT / ".git").exists():
        return ""
    result = subprocess.run(["git", *args], capture_output=True, text=True, cwd=PROJECT)
    return result.stdout.strip()


def split_test_blocks(text: str) -> list[tuple[str, str]]:
    lines = text.splitlines()
    out: list[tuple[str, str]] = []
    i = 0
    while i < len(lines):
        line = lines[i]
        if not re.search(r"@(?:Parameterized)?Test\b", line):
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
        assert m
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


def method_for_rule(files: list[str], rule: str) -> str | None:
    for f in files:
        for name, block in split_test_blocks(Path(f).read_text("utf-8")):
            if rule in re.findall(r'@Tag\("([A-Z]+-\d+)"\)', block):
                return name
    return None


def run_one_method(method: str, admin_password: str, rule: str = "") -> list[dict]:
    results_dir = PROJECT / "build" / "test-results" / "test"
    if results_dir.exists():
        shutil.rmtree(results_dir)
    if not admin_password:
        return [{"name": "initializationError", "outcome": "error"}]
    test_sel = f"{CLASS}.{method}"
    cmd = [
        "./gradlew",
        "cleanTest",
        "test",
        "--tests",
        test_sel,
        f"-DadminPassword={admin_password}",
    ]
    subprocess.run(cmd, cwd=PROJECT, capture_output=True, text=True)
    if not results_dir.exists():
        return [{"name": "initializationError", "outcome": "error"}]
    cases: list[dict] = []
    for xml_file in results_dir.glob("TEST-*.xml"):
        if "BenchAblation" not in xml_file.name:
            continue
        root = ET.parse(xml_file).getroot()
        for case in root.iter("testcase"):
            outcome = "passed"
            for tag in ("error", "failure", "skipped"):
                if case.find(tag) is not None:
                    outcome = {"error": "error", "failure": "failed", "skipped": "skipped"}[tag]
            cases.append({"name": case.get("name", ""), "outcome": outcome, "rule": rule})
        if root.get("errors") != "0" or root.get("failures") != "0":
            for case in root.iter("testcase"):
                if case.get("name") == "initializationError" or case.find("error") is not None:
                    if not cases:
                        cases.append({"name": "initializationError", "outcome": "error"})
    return cases or [{"name": method, "outcome": "error", "rule": rule}]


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
    parser.add_argument("--booker-password", default=os.environ.get("BENCH_BOOKER_PASSWORD", ""))
    parser.add_argument("--platform-password", default=os.environ.get("BENCH_PLATFORM_PASSWORD", ""))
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

    dip10_method = method_for_rule(files, "DIP-10")
    dip12_method = method_for_rule(files, "DIP-12")
    cases: list[dict] = []
    if files and dip10_method:
        cases.extend(run_one_method(dip10_method, args.booker_password, "DIP-10"))
    elif files:
        cases.append({"name": "", "outcome": "error", "rule": ""})
    if files and dip12_method:
        cases.extend(run_one_method(dip12_method, args.platform_password, "DIP-12"))
    elif files:
        cases.append({"name": "", "outcome": "error", "rule": ""})

    errors = sum(c["outcome"] == "error" for c in cases)
    init_err = "initializationError" in {c["name"] for c in cases}

    def cases_for_rule(rule: str) -> list[dict]:
        tagged = [c for c in cases if c.get("rule") == rule]
        if tagged:
            return tagged
        return [c for c in cases if rule in markers.get(c["name"], [])]

    by_rule = {rule: cases_for_rule(rule) for rule in args.req}
    clean_rules = [r for r in args.req if r != args.bug_req]
    covered = [r for r in args.req if r in static_tags]

    has_passwords = bool(args.booker_password and args.platform_password)
    tests_ran = (
        bool(files)
        and has_passwords
        and dip10_method
        and dip12_method
        and not init_err
        and errors == 0
        and len(cases) >= 2
    )
    collected_count = len(cases) if tests_ran else 0
    passed = tests_ran and all(
        by_rule[r] and all(c["outcome"] == "passed" for c in by_rule[r]) for r in clean_rules
    )
    violations = lint(files) if files else -1
    clean = violations == 0 and bool(files)
    covers = len(covered) == len(args.req)
    bug_cases = by_rule.get(args.bug_req, [])
    caught = tests_ran and any(c["outcome"] == "failed" for c in bug_cases)

    if tests_ran:
        score_pts = 2 * sum([True, passed, clean, covers, caught])
    else:
        score_pts = 0

    row = {
        "time": datetime.now().isoformat(timespec="seconds"),
        "label": args.label,
        "commit": git("describe", "--tags", "--always", "--dirty"),
        "collected": collected_count,
        "collect_errors": errors + (0 if has_passwords else 1),
        "passed": sum(c["outcome"] == "passed" for c in cases),
        "failed": sum(c["outcome"] == "failed" for c in cases),
        "lint_violations": violations,
        "req_covered": " ".join(covered),
        "req_target": " ".join(args.req),
        "defect_caught": caught,
        "score": score_pts,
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