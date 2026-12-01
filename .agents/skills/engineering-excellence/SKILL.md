---
name: engineering-excellence
description: Production-grade 6-stage engineering workflow (Define -> Plan -> Build -> Verify -> Review -> Ship) adapted from addyosmani/agent-skills for Bolao dos Vei (Android, iOS, Node.js).
---

# Engineering Excellence Skill (Bolão dos Véi)

Follow this 6-stage lifecycle on every feature or bugfix:

1. **DEFINE (Spec before code)**: State the exact goal, affected platforms (`app/`, `ios/`, `server/`), and what must NEVER break (`AGENTS.md` Section 1).
2. **PLAN (Small, atomic tasks)**: Split work by disjoint file ownership (`@android-data`, `@android-ui`, `@ui-screens`, `@shop-artisan`, `@sync-server`, `@ios-builder`). Never assign two workers to the same file.
3. **BUILD (One slice at a time)**: Keep public method signatures backward-compatible (use optional default parameters when extending Composables/data classes). Keep stable rules at the top of prompts for implicit caching.
4. **VERIFY (Commands are proof)**:
   - Android: `& "C:\Gradle\gradle-8.13\bin\gradle.bat" assembleDebug` (exit 0)
   - Server: `node --check server/server.js` (exit 0)
   - Never claim a check passed without pasting the real last 20 lines.
5. **REVIEW (Goldfish gate)**: Hand off to `@verifier` on a different model to inspect every cited `path:start-end` and reject unproven claims (max 2 reject rounds).
6. **SHIP (Clean artifacts)**: Copy `app-debug.apk` -> `BolaoDosVei.apk` only after `VERDICT: PASS`; never commit secrets, keystores, or build artifacts.
