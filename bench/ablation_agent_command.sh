#!/usr/bin/env sh
# Команда агента для bench/run_ablation.py: перебор CLI, без заглушки-«успеха».
set -eu
PROMPT="${1:?prompt required}"
WORKDIR="${PWD}"

if command -v cursor-agent >/dev/null 2>&1; then
  exec cursor-agent -p "$PROMPT" --workspace "$WORKDIR"
fi
if command -v agent >/dev/null 2>&1; then
  exec agent -p "$PROMPT"
fi
if command -v claude >/dev/null 2>&1; then
  exec claude -p "$PROMPT" --add-dir "$WORKDIR"
fi

# Claude Code через npx (нужен login / API key)
if npx --yes @anthropic-ai/claude-code@latest -p "$PROMPT" \
  --add-dir "$WORKDIR" \
  --allow-dangerously-skip-permissions 2>/tmp/ablation-claude-stderr.txt; then
  cat /tmp/ablation-claude-stderr.txt >&2
  exit 0
fi
cat /tmp/ablation-claude-stderr.txt >&2
exit 127