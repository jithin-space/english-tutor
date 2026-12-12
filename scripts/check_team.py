#!/usr/bin/env python3
"""Check that every skill named in an agent's `skill_map` exists in .claude/skills/.

Frontmatter is parsed by hand (stdlib only): `skill_map` is either `[]` or a
block list of `  - name` lines. `skill_map_pending` is ignored on purpose.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
AGENTS = ROOT / ".claude" / "agents"
SKILLS = ROOT / ".claude" / "skills"


def frontmatter(text: str) -> list[str]:
    lines = text.splitlines()
    if not lines or lines[0].strip() != "---":
        return []
    end = lines.index("---", 1) if "---" in lines[1:] else len(lines)
    return lines[1:end]


def skill_map(fm: list[str]) -> list[str]:
    names: list[str] = []
    in_map = False
    for line in fm:
        if re.match(r"^skill_map:\s*(\[\])?\s*(#.*)?$", line):
            in_map = not line.split(":", 1)[1].strip().startswith("[]")
            continue
        if in_map:
            m = re.match(r"^\s+-\s+([\w-]+)\s*$", line)
            if m:
                names.append(m.group(1))
            else:
                in_map = False
    return names


def main() -> int:
    errors: list[str] = []
    files = sorted(AGENTS.glob("*.md"))
    if not files:
        errors.append("no agent files in .claude/agents/")
    for path in files:
        fm = frontmatter(path.read_text(encoding="utf-8"))
        if not any(line.startswith("name:") for line in fm):
            errors.append(f"{path.name}: missing name")
        if not any(line.startswith("description:") for line in fm):
            errors.append(f"{path.name}: missing description")
        for skill in skill_map(fm):
            if not (SKILLS / skill / "SKILL.md").is_file():
                errors.append(f"{path.name}: skill '{skill}' not found in .claude/skills/")
    for e in errors:
        print(f"ERROR {e}")
    if not errors:
        print(f"OK: {len(files)} agent files checked")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
