#!/usr/bin/env sh
# Проверка доступных CLI агентов (для REPORT и ablation.toml). Не заглушка прогона.
set -u
prompt="${1:-}"
if [ -z "$prompt" ]; then
  echo "usage: cli_probe.sh <prompt>" >&2
  exit 2
fi

try() {
  name=$1
  shift
  echo "=== try: $name ===" >&2
  echo "command: $*" >&2
  "$@" 2>&1 | head -40 >&2
  echo "exit: $?" >&2
}

try cursor-agent -p "$prompt"
try agent -p "$prompt"
try claude -p "$prompt"
try npx --yes @anthropic-ai/claude-code@latest -p "$prompt" --output-format text

echo "No agent CLI succeeded; see stderr above." >&2
exit 127