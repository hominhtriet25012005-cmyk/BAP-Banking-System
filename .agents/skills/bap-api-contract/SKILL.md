---
name: bap-api-contract
description: >-
  Enforce BAP Bank REST API conventions, RFC 9457 Problem Details errors,
  RBAC/IDOR HTTP status codes, Decimal String amounts, stable pagination,
  OpenAPI sync, and React Portal integration standards in D:\BAP.
---

# BAP API Contract & Fullstack Integration Guide

Use this skill whenever adding or changing REST controllers, request/response
DTOs, security rules, OpenAPI contracts, frontend API clients, or Postman
collections in `D:\BAP`.

## 1. REST, DTO & Serialization Rules

- **Versioning:** Prefix all endpoints with `/api/v1/**`. Keep `/api/v1/admin/**` strictly restricted to `ROLE_ADMIN`.
- **DTO Isolation:** Never expose JPA entities from controllers. Use immutable Java `record` DTOs with Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@NotNull`, `@Size`).
- **Monetary Fields:** Always serialize and accept money amounts as **Decimal Strings** (`"500000"`). Annotate inbound amount fields with `@JsonDeserialize(using = AdminDepositController.AmountStringDeserializer.class)` to reject JSON numbers.
- **Timestamps:** Return UTC ISO-8601 `Instant` strings from Backend; convert to `Asia/Ho_Chi_Minh` on Frontend via `formatVietnamTime(...)`.
- **Pagination & Stable Sorting:** Wrap paginated list endpoints in `PageResponse<T>`, cap page size at `Math.min(pageable.getPageSize(), 100)`, and always add `"id"` as the final sort tie-breaker (e.g., `Sort.by(Sort.Direction.DESC, "createdAt", "id")`). Bounded per-customer lists such as `GET /api/v1/accounts` return a plain JSON array (`AccountSummary[]`).

## 2. Unified Error Contract (RFC 9457 Problem Details)

- Throw `BapDomainException` with explicit HTTP status and stable machine-readable `errorCode` (e.g., `INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`, `LIMIT_EXCEEDED`, `IDEMPOTENCY_KEY_CONFLICT`, `IDEMPOTENCY_KEY_EXPIRED`, `SAME_ACCOUNT_TRANSFER`, `ALREADY_REVERSED`, `RESOURCE_NOT_FOUND`).
- Let `GlobalExceptionHandler` format controller errors and keep `ProblemDetailJacksonMixin` wired into `SecurityConfig` (`authenticationEntryPoint` / `accessDeniedHandler`) so `401`/`403` errors match the exact RFC 9457 schema.
- Never leak stack traces, SQL statements, tokens, or internal IDs in error bodies.

## 3. Auth, RBAC & IDOR Status Semantics

- **Authentication:** Short-lived stateless HS256 JWT (`Authorization: Bearer <token>`). Failed logins return `401 INVALID_CREDENTIALS` and record `LOGIN_FAILED` via `AuditFacade.recordSecurityEvent(...)` (`REQUIRES_NEW`).
- **Anti-Enumeration IDOR (`404`):** Customer detail lookups outside caller ownership (`GET /api/v1/accounts/{id}`, `GET /api/v1/transactions/{id}`) MUST return **`404 RESOURCE_NOT_FOUND`**.
- **Forbidden (`403`) + Audit:** Role mismatches and unauthorized money-moving attempts (e.g., transferring from another customer's account) MUST return **`403 ACCESS_DENIED`** and record `ACCESS_DENIED_403` via independent `REQUIRES_NEW` audit.

## 4. Frontend & Postman Contract Hygiene

- **Idempotency-Key:** Every money-moving `POST` (`/api/v1/admin/transactions/deposits`, `/api/v1/transactions/transfers`) requires header `Idempotency-Key`. Frontend MUST generate a fresh UUIDv4 (`generateIdempotencyKey()`) for each new user confirmation click.
- **Frontend Client (`D:\BAP\frontend`):**
  - Keep all UI text and inline comments in Vietnamese; clearly display the simulated bank disclaimer.
  - Format VND directly on strings (`formatVnd`) without casting to JavaScript `number`.
  - Never hand-edit OpenAPI-generated type files under `frontend/src/api/generated/`.
- **Postman Collection:** Keep `postman/BAP-Bank-Release1.postman_collection.json` aligned with all active endpoints and `{{$guid}}` idempotency headers.

## 5. Verification Checklist

1. Backend: Run `.\mvnw.cmd -B verify` (JDK 21, `bap_test`) and verify controller/security/IDOR tests pass.
2. Frontend: Run `npm run typecheck` and `npm run build` in `D:\BAP\frontend` with zero errors.
3. Spec & Breaking Changes: Start Backend with `local` or `dev` profile (required to expose `/v3/api-docs`), run `npm run api:generate` in `D:\BAP\frontend` to regenerate OpenAPI TypeScript types, and review `docs/04-api-contract.md` before proposing any breaking contract change (requires Project Owner approval). Reference ADR: `docs/adr/ADR-004-security-rbac-audit.md`.
