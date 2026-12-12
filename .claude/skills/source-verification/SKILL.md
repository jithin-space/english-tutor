---
name: source-verification
disable-model-invocation: true
description: Score how credible a source is and check that cited DOIs and URLs resolve. Use before a research report goes to the team.
---

# Source verification

Two stdlib-only Python scripts from [199-biotechnologies/claude-deep-research-skill](https://github.com/199-biotechnologies/claude-deep-research-skill) (MIT per its README), copied unmodified. Run them from a scratch directory, never inside the repo; read a script before running it.

1. `python3 -I scripts/source_evaluator.py --help` scores a source's credibility (domain type, recency, authority). Use it to rank sources, not to replace judgement.
2. `python3 -I scripts/verify_citations.py --help` checks every DOI and URL in a Markdown report. It makes outbound HTTPS requests (doi.org and the cited sites), only when you run it.

Rules for the report:
- Label every claim as **sourced** (link), **tested** (our own run, commands included) or **guessed**.
- Prefer primary sources: paper, repo LICENSE file, release page. Blog posts only as pointers.
- When a check cannot run (blocked host), say so in the report. Never mark a citation verified unchecked.
