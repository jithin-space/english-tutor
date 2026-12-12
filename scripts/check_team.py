#!/usr/bin/env python3
"""Check the agent files in .claude/agents/ (stdlib only).

Rules:
- every file has `name` (equal to the file name) and `description`;
- every skill in `skill_map` exists in .claude/skills/;
- every skill in `skill_map_pending` does NOT exist yet (once it does, move it
  to `skill_map`);
- `skill_map` and `skill_map_pending` are written as `[]`, an inline list
  `[a, b]`, or a block list of `  - name` lines; anything else is an error.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
AGENTS = ROOT / ".claude" / "agents"
SKILLS = ROOT / ".claude" / "skills"
NAME = r"[\w-]+"


def frontmatter(text: str) -> list[str]:
    lines = text.splitlines()
    if not lines or lines[0].strip() != "---":
        return []
    rest = lines[1:]
    return rest[: rest.index("---")] if "---" in rest else rest


def scalar(fm: list[str], key: str) -> str | None:
    for line in fm:
        m = re.match(rf"^{key}:\s*(.*?)\s*(#.*)?$", line)
        if m:
            return m.group(1)
    return None


def name_list(fm: list[str], key: str, errors: list[str], where: str) -> list[str]:
    names: list[str] = []
    for i, line in enumerate(fm):
        m = re.match(rf"^{key}:\s*(.*?)\s*(#.*)?$", line)
        if not m:
            continue
        value = m.group(1)
        if value.startswith("["):
            inner = value.strip("[]").strip()
            items = [x.strip() for x in inner.split(",")] if inner else []
            if not value.endswith("]") or not all(re.fullmatch(NAME, x) for x in items):
                errors.append(f"{where}: cannot read `{key}: {value}`")
            return [x for x in items if re.fullmatch(NAME, x)]
        if value:
            errors.append(f"{where}: cannot read `{key}: {value}` (use [] or a list)")
            return []
        for nxt in fm[i + 1 :]:
            item = re.match(rf"^\s+-\s+({NAME})\s*$", nxt)
            if not item:
                break
            names.append(item.group(1))
        return names
    return names


def main() -> int:
    errors: list[str] = []
    files = sorted(AGENTS.glob("*.md"))
    if not files:
        errors.append("no agent files in .claude/agents/")
    for path in files:
        fm = frontmatter(path.read_text(encoding="utf-8"))
        where = path.name
        name = scalar(fm, "name")
        if not name:
            errors.append(f"{where}: missing name")
        elif name != path.stem:
            errors.append(f"{where}: name '{name}' must equal the file name '{path.stem}'")
        if not scalar(fm, "description"):
            errors.append(f"{where}: missing description")
        for skill in name_list(fm, "skill_map", errors, where):
            if not (SKILLS / skill / "SKILL.md").is_file():
                errors.append(f"{where}: skill '{skill}' not found in .claude/skills/")
        for skill in name_list(fm, "skill_map_pending", errors, where):
            if (SKILLS / skill / "SKILL.md").is_file():
                errors.append(f"{where}: '{skill}' exists now; move it to skill_map")
    for e in errors:
        print(f"ERROR {e}")
    if not errors:
        print(f"OK: {len(files)} agent files checked")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
