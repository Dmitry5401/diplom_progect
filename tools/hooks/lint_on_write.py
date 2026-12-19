"""После правки Java-теста в tests/ — прогон tools/lint_tests.py для этого файла."""
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

# Legacy product tests без @Tag — не гоняем J004/J008/J009 на каждое сохранение.
LEGACY_TEST_FILES = frozenset(
    {
        "AuthTests.java",
        "CreateBookingTests.java",
        "GetBookingTests.java",
        "UpdateBookingTests.java",
        "PatchBookingTests.java",
        "DeleteBookingTests.java",
        "RoomUiTests.java",
        "BookingFormTests.java",
        "TestBase.java",
        "TestData.java",
        "TestDataGenerationSteps.java",
    }
)


def file_path_from_stdin() -> Path | None:
    try:
        data = json.load(sys.stdin)
    except (json.JSONDecodeError, AttributeError):
        return None
    raw = (
        data.get("file_path")
        or data.get("path")
        or (data.get("tool_input") or {}).get("file_path")
        or (data.get("tool_input") or {}).get("path")
    )
    if not raw:
        return None
    file = Path(raw)
    return file.resolve() if file.is_absolute() else (ROOT / file).resolve()


def main() -> int:
    file = file_path_from_stdin()
    if not file or file.suffix != ".java" or not file.exists():
        return 0
    try:
        rel = file.relative_to(ROOT)
    except ValueError:
        return 0
    parts = rel.parts
    if "tests" not in parts or "_bad_examples" in parts:
        return 0
    if parts[-1].endswith("Tests.java") or parts[-1].endswith("Test.java"):
        pass
    else:
        return 0
    if parts[-1] in LEGACY_TEST_FILES:
        return 0
    result = subprocess.run(
        [sys.executable, str(ROOT / "tools" / "lint_tests.py"), str(file)],
        capture_output=True,
        text=True,
        cwd=ROOT,
    )
    if result.returncode == 0:
        return 0
    print(
        f"Линтер тестов: нарушения в {rel} (src/test/java/tests/AGENTS.md, J001–J014):\n"
        f"{result.stdout}{result.stderr}",
        file=sys.stderr,
    )
    return 2


if __name__ == "__main__":
    sys.exit(main())