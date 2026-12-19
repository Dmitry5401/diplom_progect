#!/usr/bin/env sh
# Команда агента для sh tools/run.sh ablation: перебор CLI по очереди, без exec на первом же бинарнике.
set -eu
PROMPT="${1:?prompt required}"
WORKDIR="${PWD}"
STDERR="${TMPDIR:-/tmp}/ablation-agent-$$.stderr"

run_ok() {
  "$@" 2>"$STDERR"
}

if command -v cursor-agent >/dev/null 2>&1; then
  if run_ok cursor-agent -p "$PROMPT" --workspace "$WORKDIR" --force --trust; then
    cat "$STDERR" >&2
    exit 0
  fi
  cat "$STDERR" >&2
fi

if command -v agent >/dev/null 2>&1; then
  if run_ok agent -p "$PROMPT" --workspace "$WORKDIR" --force --trust; then
    cat "$STDERR" >&2
    exit 0
  fi
  cat "$STDERR" >&2
fi

if command -v claude >/dev/null 2>&1; then
  if run_ok claude -p "$PROMPT" --add-dir "$WORKDIR" \
    --permission-mode acceptEdits \
    --allowed-tools "Edit Write Read Glob Grep Bash"; then
    cat "$STDERR" >&2
    exit 0
  fi
  cat "$STDERR" >&2
fi

# Claude Code через npx (нужен login / API key)
if npx --yes @anthropic-ai/claude-code@latest -p "$PROMPT" \
  --add-dir "$WORKDIR" \
  --permission-mode acceptEdits \
  --allowed-tools "Edit Write Read Glob Grep Bash" 2>"$STDERR"; then
  cat "$STDERR" >&2
  exit 0
fi
cat "$STDERR" >&2
rm -f "$STDERR"
exit 127