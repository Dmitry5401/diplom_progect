#!/usr/bin/env sh
# Компилирует Java-инструменты репозитория и запускает выбранную команду.
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/tools"
STAMP="$OUT/.stamp"
SRC_LIST="$OUT/sources.list"

need_build=0
if [ ! -f "$STAMP" ]; then
  need_build=1
else
  newer="$(find "$ROOT/tools/java" -name '*.java' -newer "$STAMP" | head -n 1 || true)"
  if [ -n "$newer" ]; then
    need_build=1
  fi
fi

if [ "$need_build" -eq 1 ]; then
  mkdir -p "$OUT"
  find "$ROOT/tools/java" -name '*.java' | sort > "$SRC_LIST"
  javac -encoding UTF-8 -d "$OUT" @"$SRC_LIST"
  touch "$STAMP"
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
