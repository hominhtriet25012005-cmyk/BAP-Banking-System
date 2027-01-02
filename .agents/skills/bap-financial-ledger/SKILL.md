---
name: bap-financial-ledger
description: >-
  Enforce BAP Bank double-entry ledger invariants, BigDecimal VND precision,
  pessimistic locking order, idempotency, retry outside transactions, reversal,
  reconciliation, and UTC time handling on any money-moving backend work.
---

# BAP Financial Ledger & Transaction Integrity Guide

Use this skill whenever implementing, modifying, or debugging deposits,
transfers, reversals, ledger postings, balance projections, locking,
idempotency, reconciliation, or future interest/loan postings in `D:\BAP`.

## 1. Monetary Precision & Limits

- **Currency (R1):** `VND` only.
- **Types:** Java `BigDecimal` only (never `float` or `double`; enforced by ArchUnit). MySQL posted VND columns use `DECIMAL(19,0)`.
- **API Serialization:** Exchange amounts as **Decimal Strings** (e.g., `"150000"`). Reject JSON numbers via `AdminDepositController.AmountStringDeserializer`. Never silently round invalid transfer amounts.
- **R1 Static Limits:** `1,000 VND` minimum, `50,000,000 VND` maximum per deposit or transfer (configured in backend properties).

## 2. Double-Entry Ledger & 3-Layer Immutability

- **Balance Equation:** Every `journal` must contain >= 2 positive `posting` lines (`amount > 0`) where `SUM(DEBIT) == SUM(CREDIT)`.
- **Account Polarity:**
  - Customer deposit accounts are **`LIABILITY`**: `CREDIT` increases balance, `DEBIT` decreases balance.
  - `SIMULATED_CASH` is **`ASSET`**: `DEBIT` increases, `CREDIT` decreases. Simulated deposit posts `DEBIT SIMULATED_CASH` / `CREDIT CUST_ACC_<id>` (ADMIN-only, no finite cap in R1, and never hot-lock a projection row for `SIMULATED_CASH`).
- **3-Layer Immutability (R1):**
  1. Application Single Writer (`LedgerFacade` only).
  2. MySQL `bap_app` grants (`SELECT`, `INSERT` only on `journal`, `posting`, `audit_log`).
  3. MySQL `BEFORE UPDATE` & `BEFORE DELETE` triggers raising `SQLSTATE '45000'`.
- **Reversal Rules (R1):** Never update/delete posted entries. Correct via a full `REVERSAL` journal referencing `reversal_of_journal_id` (`UNIQUE` — single full reversal only). Reject with `422 INSUFFICIENT_FUNDS` if recipient lacks balance and `422 ACCOUNT_FROZEN` if any involved account is `FROZEN`.
- **Balance Projection & Reconciliation:** Owned by `ledger`, updated synchronously in the same DB transaction as postings. `posting` remains the Source of Truth; verify via `reconcileAllBalances()` inside `@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)`.

## 3. Locking, Idempotency & Retry Protocol

1. **Single Synchronous Local DB Transaction:** Execute `Account` validation/locking, `Transaction` write, `Ledger` journal/posting/projection update, and mandatory financial `Audit` (`Propagation.MANDATORY`) inside one ACID local DB transaction via Public Facades. Do not split core financial writes with async events.
2. **Idempotency Claim First:** Insert and `flush()` `idempotency_record` (`UNIQUE(principal_id, operation, idempotency_key)`, collation `utf8mb4_0900_bin`) **before** locking accounts. The 24-hour retention window starts at `completed_at` (`expires_at = completed_at + 24h`).
   - Same key + same canonical SHA-256 request hash (before `expires_at`): replay original `201` response without re-debiting.
   - Same key + different hash: `409 IDEMPOTENCY_KEY_CONFLICT`.
   - Same key after `expires_at` (while the expired row remains in `idempotency_record`; periodic cleanup per ADR-003 is not yet scheduled in R1): `409 IDEMPOTENCY_KEY_EXPIRED`.
   - Business failures (`INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`): rollback and release the key.
3. **Deterministic Lock Ordering (`Account -> Ledger`, ascending `account_id`):**
   - Resolve target `accountNumber` using a **non-locking scalar lookup** (`Optional<Long>`) before acquiring locks so Hibernate L1 cache never holds stale entities.
   - Lock `bank_account` rows via separate point `SELECT ... FOR UPDATE` queries in strictly ascending `account_id` order, then lock `balance_projection` rows in strictly ascending `bankAccountId` order.
4. **Retry Outside `@Transactional`:** Place deadlock/transient retry loops (`SQLException` `1213`/`1205`) and `1062` idempotency replay handling in a non-transactional orchestrator (`DepositService`, `TransferService`, `ReversalService`) calling a separate `@Transactional(propagation = REQUIRES_NEW)` attempt service (max 3 attempts, 50ms/150ms + ±30% jitter, 2s deadline).

## 4. Timezone & Mandatory Verification

- Store timestamps as `Instant` in **UTC** (`DATETIME(6)`), display in **`Asia/Ho_Chi_Minh`**.
- Any money-moving change MUST pass `.\mvnw.cmd -B verify` on `bap_test`, including concurrency (balance contention + opposite-order cross-transfer completion and balance conservation), deadlock/transient retry outside `@Transactional`, idempotency replay/conflict/expiry, audit-failure rollback, reversal, reconciliation, and JVM timezone round-trip tests. Reference ADRs: `docs/adr/ADR-002-ledger-and-balance.md`, `docs/adr/ADR-003-transaction-locking-idempotency.md`.
