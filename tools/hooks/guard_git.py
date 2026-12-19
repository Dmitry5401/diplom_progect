"""Блокирует git commit и git push без ALLOW_GIT_WRITE=1 в окружении хука."""
import json
import os
import re
import sys

GIT_WRITE = re.compile(
    r"(?:^|[;&|(`\s])(?:[^\s;&|(`]+/)?git(?:\s+-[Cc]\s+\S+|\s+--?[\w-]+(?:=\S+)?)*\s+(commit|push)(?![\w-])"
)


def command_from_stdin() -> str:
    try:
        data = json.load(sys.stdin)
    except (json.JSONDecodeError, AttributeError):
        return ""
    for key in ("command", "tool_input"):
        block = data.get(key) or {}
        if isinstance(block, str):
            return block
        if isinstance(block, dict):
            return block.get("command", "") or block.get("cmd", "")
    return data.get("shellCommand", "") or ""


def main() -> int:
    command = command_from_stdin()
    match = GIT_WRITE.search(command)
    if not match or os.environ.get("ALLOW_GIT_WRITE") == "1":
        return 0
    print(
        f"BLOCKED: git {match.group(1)} запрещён (AGENTS.md, раздел Границы). "
        "Сообщи человеку; хук tools/hooks/guard_git.py",
        file=sys.stderr,
    )
    return 2


if __name__ == "__main__":
    sys.exit(main())