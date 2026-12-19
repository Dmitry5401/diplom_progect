"""Какой скилл проекта подходит под текст запроса (по фразам в description).

Запуск: python3 tools/skill_prompt_match.py "напиши API-тест на DIP-10"
Код выхода: 0 — ok; 1 — для контрольной фразы «чужого» запроса скилл бы сработал.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SKILLS = ROOT / ".agents" / "skills"


def load_triggers() -> dict[str, list[str]]:
    out: dict[str, list[str]] = {}
    for d in sorted(SKILLS.iterdir()):
        skill = d / "SKILL.md"
        if not skill.exists():
            continue
        text = skill.read_text("utf-8")
        m = re.match(r"^---\n(.*?)\n---\n", text, re.S)
        if not m:
            continue
        desc = ""
        for line in m.group(1).splitlines():
            if line.startswith("description:"):
                raw = line.split(":", 1)[1].strip()
                desc = json.loads(raw) if raw.startswith('"') else raw
        low = desc.lower()
        block = ""
        if "когда просят:" in low:
            block = low.split("когда просят:")[1]
        if "не используй" in block:
            block = block.split("не используй")[0]
        phrases = [p.strip() for p in re.split(r"[,;.]", block) if p.strip()]
        out[d.name] = phrases
    return out


def match_prompt(prompt: str, triggers: dict[str, list[str]]) -> list[str]:
    p = prompt.lower()
    hit = []
    for name, phrases in triggers.items():
        for phrase in phrases:
            if phrase and phrase in p:
                hit.append(name)
                break
    return hit


def main() -> int:
    prompt = " ".join(sys.argv[1:]).strip()
    if not prompt:
        print("Укажите текст запроса", file=sys.stderr)
        return 2
    triggers = load_triggers()
    hit = match_prompt(prompt, triggers)
    print(json.dumps({"prompt": prompt, "skills": hit, "triggers": triggers}, ensure_ascii=False, indent=2))
    foreign = "обнови readme проекта"
    if prompt.lower() == foreign and hit:
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())