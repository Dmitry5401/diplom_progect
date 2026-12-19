"""Детерминированные проверки Java-автотестов (JUnit 5).

Запуск:
  python3 tools/lint_tests.py [пути...]     по умолчанию src/test/java/tests без _bad_examples
  python3 tools/lint_tests.py --json
  python3 tools/lint_tests.py --expect PATH   сверка с // expect: J001
Коды выхода: 0 — нет нарушений, 1 — есть, 2 — ошибка.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import asdict, dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REQUIREMENTS = ROOT / "specs" / "requirements.md"
DEFAULT_ROOT = ROOT / "src" / "test" / "java" / "tests"

RULES = {
    "J001": "Thread.sleep в тесте: жди условие через Selenide/REST Assured, а не время",
    "J002": "бессмысленная проверка (assertTrue(true) и аналоги)",
    "J003": "try/catch в тесте глушит падение",
    "J004": "нет @Tag(\"DIP-x\") на методе @Test",
    "J005": "@Tag ссылается на правило, которого нет в specs/requirements.md",
    "J006": "в тесте нет проверки (assertThat, assertEquals, assertTrue с выражением)",
    "J007": "условная логика if в теле теста: один тест — один сценарий",
    "J008": "запрещённое слово в @DisplayName",
    "J009": "@DisplayName не по формуле «Объект: условие - результат»",
    "J010": "HTTP-вызов мимо клиента: given()/RestAssured. в теле метода @Test/@ParameterizedTest",
    "J011": "нет @DisplayName у @Test",
    "J012": "assert с || в одном выражении — прячет падение",
    "J013": "литерал id бронирования/комнаты в тесте (зависимость от чужих данных)",
    "J014": "XPath в локаторе ($x, By.xpath, xpath=)",
}

FORBIDDEN_TITLE = [
    "корректн", "правильн", "успешн", "проверка", "проверить", "работает", "тест ", "test",
    "->", "→", "—", "–", "«", "»",
]
TITLE_RE = re.compile(r"^[^:]+: .+ - .+$")
TAG_RE = re.compile(r'@Tag\("([A-Z]+-\d+)"\)')
DISPLAY_RE = re.compile(r'@DisplayName\("([^"]*)"\)')
NOT_FOUND_ID_MIN = 100_000
ID_PATTERN = re.compile(
    r"\b(getBooking|deleteBooking|findRoomIdByName|openReservation)\s*\(\s*(\d+)\s*\)"
)


@dataclass
class Violation:
    path: str
    line: int
    test: str
    rule: str
    message: str


def known_rules() -> set[str]:
    if not REQUIREMENTS.exists():
        return set()
    return set(re.findall(r"^### ([A-Z]+-\d+)\.", REQUIREMENTS.read_text("utf-8"), re.M))


def split_test_methods(text: str) -> list[tuple[str, int, int, str]]:
    """(имя метода, start_line, end_line, тело) для void-методов с @Test."""
    lines = text.splitlines()
    result: list[tuple[str, int, int, str]] = []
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
        # имя метода
        j = i
        while j < len(lines) and not re.search(r"\bvoid\s+(\w+)\s*\(", lines[j]):
            j += 1
        if j >= len(lines):
            break
        m = re.search(r"\bvoid\s+(\w+)\s*\(", lines[j])
        assert m
        name = m.group(1)
        brace = 0
        body_start = j
        k = j
        while k < len(lines):
            brace += lines[k].count("{") - lines[k].count("}")
            if brace > 0 and "{" in lines[k]:
                pass
            if brace == 0 and k > body_start and "}" in lines[k]:
                result.append((name, start + 1, k + 1, "\n".join(lines[start : k + 1])))
                i = k + 1
                break
            k += 1
        else:
            i += 1
    return result


def tags(block: str) -> list[str]:
    return TAG_RE.findall(block)


def display_names(block: str) -> list[tuple[int, str]]:
    out = []
    for i, line in enumerate(block.splitlines(), 1):
        for m in DISPLAY_RE.finditer(line):
            out.append((i, m.group(1)))
    return out


def has_assertion(body: str) -> bool:
    if re.search(r"assertThat\s*\(", body):
        return True
    if re.search(r"assert\w*\s*\(", body) and "assertTrue(true" not in body.replace(" ", ""):
        return True
    if re.search(r"\.should\s*\(", body):
        return True
    if re.search(r"\.check[A-Z]\w*\s*\(", body):
        return True
    return False


def check_block(path: str, name: str, start_line: int, block: str, rules: set[str]) -> list[Violation]:
    out: list[Violation] = []

    def add(line: int, rule: str, extra: str = "") -> None:
        out.append(
            Violation(path, line, name, rule, RULES[rule] + (f": {extra}" if extra else ""))
        )

    body_lines = block.splitlines()
    for off, line in enumerate(body_lines):
        lineno = start_line + off
        if "Thread.sleep" in line:
            add(lineno, "J001")
        if re.search(r"assertTrue\s*\(\s*true\s*\)", line):
            add(lineno, "J002")
        if line.strip().startswith("try") or " catch " in line:
            add(lineno, "J003")
        if re.match(r"\s*if\s*\(", line):
            add(lineno, "J007")
        if "||" in line and "assert" in line.lower():
            add(lineno, "J012")
        if re.search(r"\bgiven\s*\(", line) or "RestAssured." in line:
            add(lineno, "J010", line.strip())
        if "$x(" in line or "By.xpath" in line or "xpath=" in line.lower():
            add(lineno, "J014", line.strip())
        for m in ID_PATTERN.finditer(line):
            val = int(m.group(2))
            if val < NOT_FOUND_ID_MIN:
                add(lineno, "J013", f"{m.group(1)}({val})")

    req_ids = tags(block)
    if not req_ids:
        add(start_line, "J004")
    elif rules:
        for rid in req_ids:
            if rid not in rules:
                add(start_line, "J005", rid)

    if not has_assertion(block):
        add(start_line, "J006")

    titles = display_names(block)
    if not titles:
        add(start_line, "J011")
    for line_off, title in titles:
        bad = [w for w in FORBIDDEN_TITLE if w in title.lower()]
        if bad:
            add(start_line + line_off - 1, "J008", ", ".join(repr(w) for w in bad))
        if not TITLE_RE.match(title):
            add(start_line + line_off - 1, "J009", repr(title))
    return out


def lint_file(path: Path, rules: set[str]) -> list[Violation]:
    text = path.read_text("utf-8")
    rel = str(path.resolve().relative_to(ROOT)) if path.resolve().is_relative_to(ROOT) else str(path)
    violations: list[Violation] = []
    for name, start, end, block in split_test_methods(text):
        violations.extend(check_block(rel, name, start, block, rules))
    return violations


def collect(paths: list[str]) -> list[Path]:
    files: list[Path] = []
    default = [str(DEFAULT_ROOT / "_bad_examples")]
    for raw in paths or default:
        path = Path(raw)
        if not path.is_absolute():
            path = ROOT / path
        if path.is_file():
            files.append(path)
        elif path.is_dir():
            explicit = "_bad_examples" in path.parts
            for p in sorted(path.rglob("*.java")):
                if explicit or "_bad_examples" not in p.parts:
                    files.append(p)
    return files


def expected(path: Path) -> set[tuple[str, str]]:
    result, pending = set(), []
    for line in path.read_text("utf-8").splitlines():
        m = re.match(r"\s*// expect:\s*(.+)", line)
        if m:
            pending = [c.strip() for c in m.group(1).split(",")]
            continue
        fn = re.search(r"\bvoid\s+(\w+)\s*\(", line)
        if fn and pending:
            result.update((fn.group(1), code) for code in pending)
            pending = []
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description="Проверки Java-автотестов (J001–J014)")
    parser.add_argument("paths", nargs="*")
    parser.add_argument("--json", action="store_true")
    parser.add_argument("--expect", action="store_true")
    args = parser.parse_args()
    rules = known_rules()
    files = collect(args.paths)
    if not files:
        print("Нет файлов для проверки", file=sys.stderr)
        return 2
    violations: list[Violation] = []
    for path in files:
        violations.extend(lint_file(path, rules))

    if args.expect:
        want = set().union(*(expected(p) for p in files))
        got = {(v.test, v.rule) for v in violations}
        missed, extra = sorted(want - got), sorted(got - want)
        for test, rule in missed:
            print(f"НЕ НАЙДЕНО: {test} {rule}")
        for test, rule in extra:
            print(f"ЛИШНЕЕ: {test} {rule}")
        print(
            f"Самопроверка линтера: ожидалось {len(want)}, найдено {len(got)}, "
            f"пропущено {len(missed)}, лишних {len(extra)}"
        )
        return 1 if missed or extra else 0

    if args.json:
        print(
            json.dumps(
                {"files": len(files), "violations": [asdict(v) for v in violations]},
                ensure_ascii=False,
                indent=2,
            )
        )
    else:
        for v in violations:
            print(f"{v.path}:{v.line} {v.test} {v.rule} {v.message}")
        print(f"Файлов: {len(files)}, нарушений: {len(violations)}")
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())