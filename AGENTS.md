# AGENTS.md — BAP Digital Banking System (BAP Bank)

Shared operational rules for **Antigravity (Gemini — Orchestrator)** and **OpenAI Codex (Technical Agent)** working in `D:\BAP` (`BAP-Banking-System`). Keep this file concise and strictly under **15 KB** (Antigravity truncates rule files at 24 KB; Codex default cap is 32 KiB).

---

## 1. Project Identity & Simulation Disclaimer
- **Project:** BAP Digital Banking System (**BAP Bank**) — personal fullstack & software architecture research project owned by **Hồ Minh Triết (Project Owner)**.
- **Simulation Only:** No real money, no real bank accounts, no real PII/identity numbers. UI must clearly state that BAP Bank is a simulated digital bank.
- **BAP (Banking Architecture Pattern):** Research-driven architectural method applying DDD, Clean Architecture, Modular Monolith, SOLID, DI, and selective EDA, inspired by Vietcombank, Monzo Bank, and BIAN Service Landscape. Never hard-map one bank department to one software module; define boundaries by Business Capability and Bounded Context.

---

## 2. Governance & Approval Gate (Mandatory)
Only the **Project Owner** may approve:
- Implementation scope, architecture decisions, system design, database schema, API breaking changes.
- Creating or modifying source code (`codex_code` or direct writes outside approved scope).
- Phase/Release transitions, `git commit`, `git merge`, and `git push`.

**Rules:**
1. Require explicit confirmation (e.g., `APPROVED: [scope]`). Approvals apply **only** to the named scope.
2. **Never** call `codex_code` before the corresponding write scope is approved.
3. **Never** auto-commit, merge, push, or change Phase/Release.
4. **Never** silently alter LOCKED decisions or convert OPEN items into official decisions.
5. **Conflict Resolution:** When Gemini and Codex disagree, present (1) Gemini's option, (2) Codex's option, (3) pros/cons/risks, (4) reasoned recommendation, and (5) wait for Project Owner decision. Never suppress or distort the other agent's critique.

---

## 3. AI Agent Roles & Coordination
- **Antigravity / Gemini (Orchestrator):** BA, Requirements, Research, Planning, System Design, UI/UX, Frontend, Independent Review, MCP orchestration, and verification of all Codex outputs.
- **Codex (Technical Agent):** Architecture Review, Database Design, Backend, Unit/Integration/Architecture Testing, Debugging, DevOps, Code Review.
- **MCP Discipline:**
  - Use `codex_ask` for read-only analysis/review; use `codex_code` only after Approval Gate.
  - Always pass `cwd = "D:\\BAP"`.
  - Never let both agents edit the same file or overlapping scope concurrently.
  - Antigravity must verify actual files, diffs, and test results produced by Codex.
  - Never claim success without observed verification evidence.

---

## 4. Language & Repository Conventions
- **Source Code Identifiers (Java, TypeScript, SQL tables/columns, tests, API fields):** English.
- **Source Code Comments (Java, TypeScript, SQL):** Vietnamese, clear and concise, explaining *what* non-obvious business/architectural code blocks do and *why* they exist (Project Owner learning requirement). Never edit already-applied Flyway migrations (`V1..V4`) just to change comments, as that breaks Flyway checksums.
- **Documentation (`README.md`, `docs/**`, ADRs):** Vietnamese.
- **User Interface (Customer Portal & Backoffice Portal):** Vietnamese.
- **Custom BAP Skills (`.agents/skills/`):** English, concise, created **only** after business & architecture analysis is approved. Never install or overwrite skills without approval.
- **No Premature Scaffolding:** Do not create unused directories or empty modules ahead of the active Phase/Slice.

---

## 5. Locked Technology Baseline
- **Backend:** Java 21 LTS, Spring Boot, Maven (pin via Maven Wrapper once initialized), Spring Security + JWT, Spring Data JPA/Hibernate, Spring Modulith, Jakarta Bean Validation, Springdoc OpenAPI, Lombok (where appropriate).
- **Frontend:** Single ReactJS + TypeScript project (Vite, Material UI, React Router, TanStack Query, Axios, Recharts if needed) hosting **2 Portals** (Customer Portal + Backoffice Portal). Generate TypeScript types from OpenAPI spec; never hand-edit generated files.
- **Database:** MySQL InnoDB (native local installation; no containers required locally), Flyway Migration, Hibernate `validate`.
- **Testing:** JUnit, Mockito, Spring Boot Test, ArchUnit, Spring Modulith Verification, Postman, **isolated MySQL Test Database**.
- **CI:** GitHub Actions may use a pinned MySQL service container matching the local MySQL version; local dev stays native MySQL.
- Never add dependencies or alter the stack without Project Owner approval. Verify version compatibility before initializing projects.

---

## 6. Architecture & Module Ownership Rules
- **Style:** Modular Monolith + Spring Modulith + DDD + Clean Architecture, **Package by Feature**.
- **Release 1 Modules (6):** `Identity & Access`, `Customer`, `Account`, `Transaction`, `Ledger`, `Audit`.
- **Strict Boundaries:**
  - Closed modules; expose only narrow Public API/Facade contracts or appropriate Domain Events.
  - **Zero** circular dependencies across modules.
  - **No** direct access to another module's internal classes, JPA entities, or Repositories.
  - **No cross-module database Foreign Keys.** Use intra-module FKs only; validate cross-module references via Public Facade inside the same transaction.
  - Keep Shared Kernel minimal; never mark shared modules `OPEN` just to bypass verification errors.
  - Never disable, weaken, or skip Spring Modulith or ArchUnit tests.

---

## 7. Approved Release 1 Financial & Domain Baseline
- **Currency & Amounts:** VND only in MVP. Java `BigDecimal` only (never `float`/`double`). Posted VND columns use `DECIMAL(19,0)`. API exchanges amounts as **Decimal Strings**. Never silently round invalid transfer amounts.
- **Static Transaction Limits (R1):** Minimum `1,000 VND`, maximum `50,000,000 VND` per deposit or transfer (backend config). Daily/tiered limits deferred to Release 2.
- **Time Handling:** Use `Instant` for transaction timestamps; store in **UTC**, display in **`Asia/Ho_Chi_Minh`**. Test round-trip consistency across Java/JDBC/MySQL including a JVM running in `Asia/Ho_Chi_Minh`.
- **Double-Entry Ledger:**
  - Sum of `DEBIT` must equal sum of `CREDIT` for every journal.
  - Immutable append-only entries — never hard-delete or update posted entries.
  - R1 immutability enforcement: **Application Single Writer** (`Ledger` module) + **DB runtime grants (`SELECT`/`INSERT` only) and `BEFORE UPDATE`/`BEFORE DELETE` triggers on immutable ledger entry tables (`journal`, `posting`)** (excluding the mutable `balance_projection` table; no Stored Procedures in R1).
  - **Balance Projection** is owned by **`Ledger`** and updated synchronously in the same transaction as postings; `Ledger` postings remain the Source of Truth, verified by reconciliation.
- **Simulated Deposit:**
  - Executed by **`ADMIN`** only via Backoffice Portal (customers cannot self-deposit).
  - Accounting model: `DEBIT SIMULATED_CASH` / `CREDIT CUSTOMER_DEPOSIT_LIABILITY` (no finite cap pool in R1).
- **Reversal (R1):**
  - Implemented in **Backend (Domain/Service) + Integration Tests** in R1 (UI deferred to R2).
  - Single full reversal per original transaction only; reject if recipient account lacks sufficient balance (no negative customer balances in MVP) or if an involved account is `FROZEN`.
- **Transaction Integrity & Concurrency:**
  - Synchronous single Local DB Transaction across `Account`, `Transaction`, `Ledger`, and mandatory `Audit` via Public Facades (no async events splitting core debit/credit/ledger/audit writes).
  - **Pessimistic Locking** ordered strictly as **`Account → Ledger`** in **ascending `account_id` order** (point lookups).
  - Bounded deadlock/transient retry **outside** the failed `@Transactional` boundary; never double-debit.
- **Idempotency:**
  - Enforce uniqueness on `(principal_id, operation, idempotency_key)` and verify canonical request payload.
  - Claim and complete within the same transaction in R1.
  - Business errors (`INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`) **rollback and release the key**; Frontend must generate a new `Idempotency-Key` for each new user confirmation action.
  - Idempotency record retention: **24 hours** (exact start timestamp and expired-key cleanup/reuse semantics to be finalized in ADR-003).
- **Auth & Audit (R1):**
  - Default `ADMIN` via safe seed/migration; `CUSTOMER` self-registers via Customer Portal.
  - `ADMIN` R1 scope: list customers/accounts/transactions, simulated deposit, lock/unlock account, view Ledger & Audit Log.
  - IDOR protection R1: Customer detail lookups (`GET /accounts/{id}`, `GET /transactions/{id}`) outside caller ownership return `404 Not Found` (anti-enumeration); role mismatches and unauthorized transfer attempts return `403 Forbidden` with `ACCESS_DENIED_403` audit.
  - JWT R1: Short-lived stateless Access Token only (Refresh Token & blacklist deferred to R2).
  - Audit R1: Synchronous in-TX audit for successful financial transactions (Deposit, Transfer, Reversal); operational/security audit for failed login, `403` unauthorized access, and Admin actions (lock/unlock account).

---

## 8. Database & Testing Guardrails
- **Absolute Rule:** Integration tests must run **only** against an isolated **MySQL Test Database** (e.g., `bap_test`), never against the dev database (`bap_dev`) or real data. Test profiles must fail fast if misconfigured.
- **No Fake Green Builds:** Never delete, skip, or weaken tests to pass. Never commit secrets, passwords, or real tokens.
- **Mandatory Verification for Money-Moving Changes:** Unit tests + Integration tests on MySQL Test DB (including concurrency, idempotency, rollback, reversal, reconciliation, timezone) + Spring Modulith + ArchUnit must pass before reporting completion.

---

## 9. Vertical Slice Workflow
Follow for every feature:
1. Requirements Analysis → 2. Business Rules → 3. Design/ADR → 4. Plan → 5. **Approval Gate** → 6. Backend Implementation → 7. Backend Testing → 8. Frontend Implementation → 9. API Integration → 10. Fullstack Testing → 11. Independent Review → 12. Update Docs → 13. Project Owner Acceptance.
