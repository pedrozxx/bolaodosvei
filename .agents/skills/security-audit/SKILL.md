---
name: security-audit
description: Focused vulnerability discovery, reproduction, and patching checklist (inspired by google/mantis) for Bolao dos Vei (Node.js sync server, Android, iOS).
---

# Security Audit Skill (Bolão dos Véi)

Run this checklist before any public release or backend change:

1. **Secrets & Repo Hygiene**: Verify `git ls-files` contains zero API keys, tokens, keystores (`*.jks`, `*.keystore`), `local.properties`, or runtime DBs (`server/salas_db.json`).
2. **Node.js Sync Server (`server/server.js`)**:
   - Enforce strict body size limit (`<= 256 KB`, return HTTP `413` on overflow) using `Buffer.concat` + `req.on("error")`.
   - Reject non-plain-object JSON payloads (`400`) and reserved prototype keys (`__proto__`, `constructor`, `prototype`) in room/user IDs.
   - Persist `salas_db.json` atomically (`tmp` + `rename`) and return HTTP `500` on write errors.
   - Bound array lengths (e.g. max 100 chat messages per room, max 500 chars per message).
3. **Mobile Clients (`AppRepository.kt` / `AppRepository.swift`)**:
   - Store local passwords hashed with SHA-256 (`sha256:` prefix) with backward-compatible migration.
   - Never crash on malformed persisted JSON (wrap per-entry parsing in `try/catch`).
   - Enforce prediction lock (`status == SCHEDULED`) before saving or toggling Coringa 2x.
