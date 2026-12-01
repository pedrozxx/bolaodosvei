---
name: elephant-goldfish-review
description: Elephant-Goldfish review protocol (adapted from google/elephant-goldfish-model): design with full-context Elephant, review with zero-bias Goldfish verifier.
---

# Elephant-Goldfish Review Protocol

> "Design with an elephant. Review with a goldfish."

## Roles
- **Elephant (`@coordinator` on Gemini 4 Neon)**: Holds full project history, architecture decisions, and user preferences. Drafts exact specs, shared contracts, and file-ownership boundaries.
- **Goldfish (`@verifier` on a different model, strictly read-only)**: Reviews ONLY the resulting files, diffs, and referenced contracts — **without** trusting worker summaries or unstated assumptions.

## Goldfish Review Checklist
1. **Fresh-Eyes Contract Check**: Open every cited file and 1-based line range with `read_file`. Confirm callers and callees match exact parameter names, types, and nullability.
2. **Expose Hidden Assumptions**: Check timezone handling (UTC vs local), light vs dark theme contrast, offline/empty states, and cross-platform Android <-> iOS <-> Node.js JSON field parity.
3. **Proof Over Claims**: Re-run verification commands (`gradle.bat assembleDebug`, `node --check server/server.js`) and paste the last 20 lines verbatim.
4. **Bounded Loop**: Issue `VERDICT: PASS` or `VERDICT: REJECT (Round 1/2 | Round 2/2)`. Escalate to `@coordinator`/user if defects remain after Round 2.
