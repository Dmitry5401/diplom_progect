"""Покрытие DIP-x: @Tag в тестах + известное соответствие существующих классов."""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REQ = ROOT / "specs" / "requirements.md"
TESTS = ROOT / "src" / "test" / "java" / "tests"

# Существующие тесты без @Tag (не меняем файлы) — трассировка по классу
KNOWN = {
    "AuthTests": ["DIP-1", "DIP-2"],
    "CreateBookingTests": ["DIP-3", "DIP-4"],
    "GetBookingTests": ["DIP-5", "DIP-6"],
    "UpdateBookingTests": ["DIP-7"],
    "PatchBookingTests": ["DIP-8"],
    "DeleteBookingTests": ["DIP-9"],
    "RoomUiTests": ["DIP-11"],
    "BookingFormTests": [],
}


def all_requirements() -> list[str]:
    return re.findall(r"^### ([A-Z]+-\d+)\.", REQ.read_text("utf-8"), re.M)


def tags_in_file(path: Path) -> set[str]:
    return set(re.findall(r'@Tag\("([A-Z]+-\d+)"\)', path.read_text("utf-8")))


def main() -> int:
    covered: set[str] = set()
    for cls, rules in KNOWN.items():
        if any(TESTS.rglob(f"{cls}.java")):
            covered.update(rules)
    for path in TESTS.rglob("*.java"):
        if "_bad_examples" in path.parts:
            continue
        covered.update(tags_in_file(path))
    reqs = all_requirements()
    missing = [r for r in reqs if r not in covered]
    print("| Правило | Покрыто |")
    print("|---|---|")
    for r in reqs:
        print(f"| {r} | {'да' if r in covered else 'нет'} |")
    if missing:
        print(f"\nНепокрыто (ожидаемо для bench): {', '.join(missing)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())