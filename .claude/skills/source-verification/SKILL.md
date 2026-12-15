---
name: source-verification
disable-model-invocation: true
description: Check that a research report's sources are credible and its citations are real. Use before a report goes to the team.
---

# Source verification (checklist, no scripts)

Method adapted from the public deep-research workflow idea (source triangulation, claim-level checks); no third-party code is included.

For every claim in a report:
1. Open the cited link yourself (WebFetch or `curl`). If it fails or is blocked, say so; never mark it verified unchecked.
2. Prefer primary sources: paper, repo LICENSE file, release page, model card. Treat blogs and aggregators as pointers only.
3. Check that the source actually says what the report says (quote the line in your notes).
4. For papers, confirm the DOI or arXiv id resolves to the same title and year.
5. Rank credibility: primary and recent > maintained docs > community posts. Two independent sources for any number that drives a decision.
6. Label each claim **sourced** (link), **tested** (our run, commands included) or **guessed**.

List unverified items at the end of the report under "Not checked".
