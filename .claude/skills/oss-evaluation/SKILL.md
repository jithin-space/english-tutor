---
name: oss-evaluation
disable-model-invocation: true
description: Compare open-source libraries or models for our stack. Use when a spike asks "which tool should we use" (licence, maintenance, fit, benchmark).
---

# OSS evaluation checklist

Compare 3 or 4 options in one table. Our repo is AGPL-3.0; the server is Python 3.12 on a 16 GB CPU-only laptop; the app is Kotlin/Compose.

| Check | How to verify | Fail if |
|---|---|---|
| Code licence | Read the LICENSE file in the repo, not the README badge | GPL-2.0-only, non-commercial, no licence file |
| Model weights and data licence | Model card; training-data terms | CC-NC, "research only", gated download we cannot automate |
| Maintenance | Last release, last commit, open issue age, bus factor | No release in 12 months with open breakage |
| Install on our stack | `pip install` in a clean venv on Python 3.12; wheel for Linux x86_64 and aarch64 | Needs GPU, or a build chain we cannot reproduce |
| Runtime behaviour | Does it download models or code at runtime? | Silent runtime downloads (we need pinned, checksummed assets) |
| Fit and accuracy | Run on our sample audio/text; record numbers | Result not reproducible |
| Cost | CPU time, RAM, latency per request on the laptop | Over budget set by Vikram |

Output: the table, one recommendation, and the top risk of each option. Licence compatibility is a fact to report; the licence choice itself stays with Jithin.
