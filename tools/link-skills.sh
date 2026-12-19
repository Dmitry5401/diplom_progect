#!/usr/bin/env sh
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/.cursor"
rm -rf "$ROOT/.cursor/skills"
ln -s ../.agents/skills "$ROOT/.cursor/skills"
echo "OK: .cursor/skills -> .agents/skills"