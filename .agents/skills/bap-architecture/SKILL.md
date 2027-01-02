---
name: bap-architecture
description: >-
  Enforce BAP (Banking Architecture Pattern) Modular Monolith boundaries, Spring
  Modulith rules, ArchUnit invariants, Flyway database ownership, and test
  isolation when designing, coding, or reviewing backend modules in D:\BAP.
---

# BAP Architecture & Module Boundary Guide

Use this skill whenever adding or modifying modules, packages, JPA entities,
Flyway migrations, or architecture tests in `D:\BAP\backend`.

## 1. Module Topology & Ownership

Organize the backend by **Package by Feature** under `com.bap.bank.<module>`:

- **Release 1 modules (6):** `identity`, `customer`, `account`, `transaction`, `ledger`, `audit`.
- **Minimal Shared Kernel:** `shared` exposes named interfaces (`shared :: error`, `shared :: web`) plus internal config. Never mark `shared` as `OPEN` just to silence Spring Modulith verification errors.
- **Unidirectional dependency DAG (zero cycles, live R1 `package-info.java` edges):**
  - `transaction` -> `account`, `customer`, `identity`, `ledger`, `audit`, `shared :: error`, `shared :: web`
  - `account` -> `customer`, `identity`, `ledger`, `audit`, `shared :: error`, `shared :: web`
  - `customer` -> `identity`, `shared :: error`, `shared :: web`
  - `identity` -> `audit`, `shared :: error`
  - `ledger` -> `shared :: error`, `shared :: web`
  - `audit` -> `shared :: error`, `shared :: web`

## 2. Hard Boundary Rules

1. **Closed Modules Only:** Expose narrow Public Facades, commands, and result records at the module root package (`com.bap.bank.<module>`). Keep controllers, services, entities, and repositories inside `internal/`.
2. **No Cross-Module Internal Access:** Never import another module's `..internal..` classes, JPA entities, or Spring Data repositories.
3. **No Cross-Module Database Foreign Keys:** Use intra-module FKs only (e.g., inside `ledger` or `transaction`). Validate cross-module references via Public Facade inside the same DB transaction.
4. **No Premature Scaffolding:** Do not create empty modules or unused folders ahead of the approved Phase/Slice.
5. **Governance & Language:**
   - Require explicit Project Owner approval (`APPROVED: [scope]`) before editing code, schema, or running `codex_code`.
   - Use **English** for identifiers (Java, TypeScript, SQL, API fields) and **Vietnamese** for concise inline comments explaining non-obvious business/architectural blocks, documentation (`docs/**`), and UI.

## 3. Database & Flyway Safety

- **Never edit already-applied Flyway migrations** (`V1..V4`) — even for comments — because it breaks Flyway checksum validation. Always add a new `V<next>__*.sql` migration for approved schema changes.
- Keep `spring.jpa.hibernate.ddl-auto=validate`; never switch to `update` or `create-drop`.
- Preserve least-privilege MySQL separation: `bap_migrator` owns DDL/Flyway; `bap_app` runs the app with table-level DML grants (`SELECT`/`INSERT` only on immutable tables `journal`, `posting`, `audit_log`).
- Run integration tests **only** against isolated `bap_test`. Never weaken or bypass `TestDatabaseSafetyGuard`.

## 4. Mandatory Verification

After any architectural or module change, run the full verification suite on JDK 21 against `bap_test` using environment-provided credentials (never hardcode real passwords or machine-specific paths in committed files):

```powershell
$env:JAVA_HOME = '<JDK_21_HOME>'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:BAP_TEST_DB_APP_USER = '<BAP_TEST_DB_APP_USER>'
$env:BAP_TEST_DB_APP_PASSWORD = '<BAP_TEST_DB_APP_PASSWORD>'
$env:BAP_TEST_DB_MIGRATOR_USER = '<BAP_TEST_DB_MIGRATOR_USER>'
$env:BAP_TEST_DB_MIGRATOR_PASSWORD = '<BAP_TEST_DB_MIGRATOR_PASSWORD>'
Set-Location 'D:\BAP\backend'
.\mvnw.cmd -B verify
```

Confirm `BapArchitectureTest` (Spring Modulith + ArchUnit) and all `*IT` classes pass with zero skipped or weakened tests. Reference ADRs: `docs/adr/ADR-001-module-boundaries.md`.
