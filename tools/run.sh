#!/usr/bin/env sh
# Компилирует Java-инструменты репозитория и запускает выбранную команду.
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/tools"
STAMP="$OUT/.stamp"
SRC_LIST="$OUT/sources.list"
LOCK="$OUT/.lock"

quote_javac_arg() {
  # javac @argfile splits on whitespace unless the path is quoted.
  printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g; s/^/"/; s/$/"/'
}

needs_build() {
  if [ ! -f "$STAMP" ]; then
    return 0
  fi
  newer="$(find "$ROOT/tools/java" -name '*.java' -newer "$STAMP" | head -n 1 || true)"
  [ -n "$newer" ]
}

mkdir -p "$OUT"
# Serialize overlapping hooks/commands that share build/tools.
if command -v flock >/dev/null 2>&1; then
  exec 9>"$LOCK"
  flock 9
fi

if needs_build; then
  find "$ROOT/tools/java" -name '*.java' | sort | while IFS= read -r src; do
    quote_javac_arg "$src"
    printf '\n'
  done > "$SRC_LIST"
  javac -encoding UTF-8 -d "$OUT" @"$SRC_LIST"
  touch "$STAMP"
fi

if command -v flock >/dev/null 2>&1; then
  flock -u 9
fi

if [ "$#" -lt 1 ]; then
  echo "usage: sh tools/run.sh <lint|skills|skill-match|trace|audit|guard-git|lint-on-write|score|report|ablation|prepare-workdirs|trial-artifacts|score-manifest> [args...]" >&2
  exit 2
fi

tool="$1"
shift
case "$tool" in
  lint) main="diplom.tools.LintTests" ;;
  skills) main="diplom.tools.CheckSkills" ;;
  skill-match) main="diplom.tools.SkillPromptMatch" ;;
  trace) main="diplom.tools.Trace" ;;
  audit) main="diplom.tools.AuditInstructions" ;;
  guard-git) main="diplom.tools.hooks.GuardGit" ;;
  lint-on-write) main="diplom.tools.hooks.LintOnWrite" ;;
  score) main="diplom.bench.Score" ;;
  report) main="diplom.bench.Report" ;;
  ablation) main="diplom.bench.RunAblation" ;;
  prepare-workdirs) main="diplom.bench.PrepareWorkdirs" ;;
  trial-artifacts) main="diplom.bench.TrialArtifacts" ;;
  score-manifest) main="diplom.bench.ScoreManifest" ;;
  *)
    echo "неизвестная команда: $tool" >&2
    exit 2
    ;;
esac

exec java -Dfile.encoding=UTF-8 -cp "$OUT" "$main" "$@"
