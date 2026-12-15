---
name: spike-report
disable-model-invocation: true
description: Run a reproducible technical spike and write the report and ADR draft. Use for every Jimmy spike.
---

# Spike report

Keep spike code in a scratch directory, not the repo. Write to `/mnt/project-files/research/<Topic> (Mon YYYY).md`, under 4 pages:

1. **Question** and the decision it feeds (one paragraph).
2. **Options** considered and why others were dropped (use `oss-evaluation`).
3. **Method**: pinned versions, sample files (name, length, source), exact commands. Another person must be able to rerun it.
4. **Results**: one table with accuracy, latency, CPU, RAM. Mark each number tested, sourced or guessed. Say what could not be tested (blocked downloads, no GPU).
5. **Recommendation**: one option, the reason, the main risk, and a rough integration plan for Sam (server) or Kiran (Android).
6. **ADR draft** (only when asked): copy `docs/adr/0000-template.md`; Vikram files it.

Run `source-verification` on the report before handing it over.
