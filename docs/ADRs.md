# Architecture Decision Records (ADRs) — Milestone 0

> Recorded by **Shivam (Technical Lead)** on **2026-12-28** during Milestone 0 review of `SYNFORGE-WORKPLAN FINAL.md` and `SYNFORGE-TECHNICAL-ARCHITECTURE FINAL.md`.

## Summary Table (`D-01` – `D-23`)

| ID | Topic | Status | Final Decision | Follow-up / Owner |
|---|---|---|---|---|
| `D-01` | Tech stack (§2) | Accepted | Accept proposed §2 stack. Also note planned additions `shadcn/ui` (UI components) and `Tree-sitter` (code parsing) in stack docs. | All |
| `D-02` | LangChain / LangGraph | Resolved | Python `/agents` service using LangGraph + LangChain (§9.8). | Piyush |
| `D-03` | Parallel agents & workflows | Resolved | Deferred to V1 / Phase 7 (§17.1). MVP runs one role at a time. | All |
| `D-04` | UX PDF comparison | Verified | All core sections (1–8, 10) of `SynForge_Updated_User_Experience F.pdf` are covered. Minor deferred notes: detailed analytics (`[F]`), complex workflow builder (`V1`), pricing placeholder (`D-17`), and verify phone task composer & permission editing at `CP5`. | Shivam / Ayush |
| `D-05` | Supported project stacks | Decided (Phase 1) | 3 sandbox base images: **Node.js** (JS, TS, React, Next.js, Node.js), **Java/Maven** (Java, Spring Boot), **Python** (Python, FastAPI). Static validation only for Docker (`Dockerfile`/`docker-compose.yml` — never mount Docker socket per §20.3) and SQL; live DB containers (PostgreSQL/MySQL/MongoDB) in sandboxes deferred post-MVP. | Piyush (`P1-03`, `runner/images/`) |
| `D-06` | First real LLM provider | **Deferred to Phase 2** | Decide before `P2-03` based on whichever approved provider key/credits are available (Anthropic, OpenAI, or Gemini). Keep `LLM_PROVIDER=fake` meanwhile. | Shivam / Piyush |
| `D-07` | Workspace ID on SSE streams | Accepted | Pass `?workspaceId=<id>` query parameter on SSE URLs; backend verifies membership. | Kush / Ayush |
| `D-08` | PR creation after approval | **Decided (Option B)** | Clicking **Approve** (`POST /tasks/{id}/approve`) automatically pushes the branch and opens a GitHub PR when `pr_enabled=true` (patch download when `false`). Keep `POST /pull-request` only for manual retry if GitHub fails. Merge still requires explicit human action. | Kush (`K4-01`/`K4-02`) |
| `D-09` | Contract participants | Accepted (Option A) | Store `plan.participants`, include in `content_hash`, and mirror to `task_participants`. | Piyush / Kush |
| `D-10` | `jobs.workspace_id` | Done on `dev` | Added in Flyway baseline (`K0-02`) and filtered in claim query for stop-all. | Kush |
| `D-11` | Demo grant expiry | Accepted (Option A) | Store `constraints = {"runId": ...}`; policy rejects the grant after the demo run ends. | Kush (`K4-04`) |
| `D-12` | Contract `risks` storage | **Decided (Option B)** | Add a dedicated `risks` column (`jsonb NOT NULL DEFAULT '[]'`) on `work_contracts` via a Flyway migration before `contracts-v1`. | Kush |
| `D-13` | `currentRunId` & `patchUrl` | Accepted (Option A) | Include `currentRunId` on task detail and `patchUrl` on result responses. | Kush / Ayush |
| `D-14` | Extra Workplan paths & MSW | Accepted (Option A) | Accept `common/port/`, `PassportController.java`, `ArtifactStore`, `application-execution.yml`, `docs/devlog/`, and **MSW** for web mocks. | All |
| `D-15` | Hosting, runner & protocol | Open (Phase 3 / 6) | Default: HTTPS + mTLS Worker↔Runner; `runc` locally, gVisor (`runsc`) in staging/prod. | Shivam / Kush / Piyush |
| `D-16` | Data retention & legal review | Open (Phase 6) | Default: 90-day log retention; legal/privacy review (e.g., DPDP Act 2023) before real users. | Shivam |
| `D-17` | Pricing & payments | Open (Phase 5) | Default: placeholder pricing page; no payment system in MVP. | Shivam / Ayush |
| `D-18` | Auth for `/draft-contract` & `/briefing` | Accepted (Option A) | Short-lived service token signed by Java (no run ID exists yet). | Piyush |
| `D-19` | Control state & guidance to Python | Accepted (Option A) | Every `/internal/budget/reserve` response returns control state (pause/stop/cancel) and unread guidance. | Piyush |
| `D-20` | Hand-offs & findings persistence | Accepted (Option A) | Send as typed `/internal/events`; Java persists them. | Piyush |
| `D-21` | Role files & prompts location | Accepted (Option A) | Role YAMLs stay in `server/src/main/resources/roles/` (passed to Python at run start); `agents/roles/` holds subgraph code; prompts live in `agents/prompts/`. | Piyush / Kush |
| `D-22` | Outdated §3 & §14.2 diagrams | Accepted (Option A) | Updated in `SYNFORGE-TECHNICAL-ARCHITECTURE FINAL.md` to reflect Java Worker calling Python `/agents` (§9.8). | Shivam |
| `D-23` | Decision notifications | Open (Phase 4 start) | Default: email + in-app alerts for pending approvals and results ready for review (`K4-05`). | Kush |

## Port & Contract Decisions (`P0-02` / `C6` Review — 2026-12-28)

| # | Question | Decision | Follow-up / Owner |
|---|---|---|---|
| `C6-01` | Add `TaskMessages.answer` and `ApprovalRequests.status` for run resume? | **Approved.** Workspace/task-scoped, return immutable records (`Optional`/nullable for unanswered `answer`), covered by `*PortContractTest`. | Piyush & Kush |
| `C6-02` | Use `POL_DEFAULT_DENY` as rule ID when no policy rule matches? | **Approved.** Add `POL_DEFAULT_DENY` as the explicit fallback rule in `policy.yaml` with a unit test. | Kush (`K2-02`) |
| `C6-03` | How should `PolicyEngine` match plain-word contract exclusions (`"Database schema"`)? | **No fuzzy word matching.** Keep exclusions as human-readable text (UI/LLM context) plus **explicit path globs** (e.g. `**/db/migration/**`, `**/*.sql`) enforced deterministically after path & symlink normalization (§14.6). | Piyush (`C3`) & Kush (`K2-02`) |
| `C6-04` | Add `fence` to `ActivityLog` and `TaskTransitions`? | **Yes, add before `contracts-v1`.** Keep existing `TaskTransitions.transition(...)` for API/user calls and add a worker overload taking `(jobId, fence)`; verify `(jobId, fence)` in `ActivityLog.append(...)` in the same transaction. | Piyush & Kush |
| `C6-05` | Who owns `internal_idempotency_keys`? | **Kush** (same as `idempotency_keys`; `scope` like `run:<runId>` or `svc:<tokenId>`). Added to Kush's row in `SYNFORGE-WORKPLAN FINAL.md` §0. Piyush retains `tool_calls`. | Kush |

## BYOK, Free Trial & Execution Memory ADRs (2026-12-28)

| ID | Decision | Summary |
|---|---|---|
| `ADR-LLM-01` | BYOK primary + isolated Free Trial | BYOK (`ai.synforge.byok`) is the primary production mode. Free Trial (`ai.synforge.freetrial`, `V10__free_trial.sql`, optional `features/free-trial/`) is gated by `SYNFORGE_FREE_TRIAL_ENABLED=false` and must be removable without affecting BYOK. |
| `ADR-LLM-02` | Hard `NO_SILENT_FALLBACK` invariant | `task_runs.execution_mode` (`byok` / `free_trial`) is immutable at run creation. A `byok` run **never** routes into `freetrial/` or uses SynForge-funded keys. |
| `ADR-LLM-03` | Single shared Gateway & Runtime | Both modes share `agents/llm/` (Common LLM Gateway + `fake`/Anthropic/OpenAI/Gemini adapters) and `agents/graphs/` (LangGraph runtime). Zero duplicated runtime, state manager, or tool execution. |
| `ADR-LLM-04` | Dual-layer Execution Memory | Audit confirmed Execution Memory is **not implemented yet** (`DOCUMENTED BUT NOT IMPLEMENTED`). Design: Java PostgreSQL `run_checkpoints` (`V9`) is the durable source of truth; Python `agents_checkpoints` schema (`synforge_agents` user, created in `V8__agents_checkpoint_schema.sql`) holds transient graph state; check `tool_calls` before retrying timed-out calls; never store API keys/tokens in checkpoints. |
| `ADR-COLLAB-01` | Individual AI employee interaction deferred to V1 (2026-12-30) | Confirmed **not** part of MVP / `contracts-v1` (zero Phase 1 changes). MVP stays sequential with a single shared `task_messages` thread and structured `handoffs`. V1 (`contracts-v2`, Phase 7, §17.1) will extend `task_messages` with nullable `target_employee_id` + `reply_to_message_id`, filter `Guidance` per employee, isolate direct threads inside `StateGraph`, and add an optional read-only `EMPLOYEE_REPLY` turn while keeping `handoffs` for employee ↔ employee collaboration. |
| `ADR-SEC-01` | BYOK API key lifecycle & zero-key runtime hardening (2026-12-30) | Approved from BYOK security audit (`K2-05`, `P2-04`, `A2-05`): (1) target production architecture routes provider calls via Java LLM Proxy (`/internal/llm/complete`) so Python `/agents` never sees raw BYOK keys (requires `contract-change`); (2) AES-256-GCM envelope encryption binds AAD `(workspace_id\|id\|provider\|key_version)` and crypto-shreds `encrypted_key`/`wrapped_dek` on disconnect; (3) never auto-revoke user's upstream provider key after a task — re-check `status='active'` before every LLM call to halt revoked in-flight runs; (4) fixed provider egress allow-list, no `LLM_API_KEY` env outside `local`, `/llm/credentials` + `/validate` rate limits, HMAC `request_hash`, expanded + exact-key redaction, `keyHint` regex supporting `-`/`_` + `writeOnly: true`. |
| `PR-38-REV` | Runner contract & `BudgetService` scope confirmed (2027-01-02) | **Approved:** (1) `contracts/runner.yaml` (`256 MB` archive limit, max `4` concurrent sandboxes / 16 GB, `{message}` error body); (2) `BudgetService.settle`/`release` take `Scope` comparing `workspace` + `run` (`NOT_FOUND` on mismatch; employee not compared on settle); (3) `ContractDrafter.DraftRequest` + `/internal/llm/complete` batched into one `contract-change` before `P2-02`; (4) `AGENT_TOKEN_SECRET` (server only) & `AGENT_SHARED_SECRET` (shared with `agents/`) documented in TA §5. |
| `P1-DEC-01` | OAuth & GitHub callback failure redirects (2027-01-02) | Failed browser `GET /auth/{provider}/callback` returns `302` to `${APP_BASE_URL}/signin?error=<code>` (`oauth_denied`, `oauth_state_invalid`, `oauth_failed`). Failed `GET /github/callback` returns `302` to `${APP_BASE_URL}/connect/github?error=<code>` (`github_install_denied`, `github_state_invalid`, `github_failed`). Never include raw provider messages or tokens. Follow-up `contract-change` in `contracts/openapi.yaml` during `K1-02`/`K1-04`. |
| `P1-DEC-02` | Sandbox package registry proxy (`P1-03`, 2027-01-02) | Single lightweight **Squid** allow-list proxy container (`infra/docker-compose.yml`, `http://registry-proxy:3128` via `REGISTRY_PROXY_URL`) allowing HTTPS `CONNECT :443` **only** to `registry.npmjs.org`, `repo.maven.apache.org`, `pypi.org`, and `files.pythonhosted.org` (explicitly denying RFC1918, loopback, and `169.254.169.254`). Attached only when `network.packages` is granted; if unset/unavailable, `P1-03` dependency installs fail honestly as a limitation (`not_run`) — never enable open egress. |
| `P1-DEC-03` | Self-host web fonts before `A6-02` CSP (2027-01-02) | Self-host fonts locally in `apps/web/` before `A6-02` so production keeps `font-src 'self'` with zero external requests to Google Fonts. Does not block Phase 1. |

### PR #15 (`P0-02`) Additional Confirmations (2026-12-28)
- `PolicyEngine.Resource`: add nullable `String command` so `run_command` enforces `allowedCommands`.
- `Q5`: expose a small `InternalIdempotencyStore` port in `common/port/` (implemented by Kush, called by `agentclient/` `/internal/*` handlers).
- `is_demo`: `BudgetService.reserve` looks up `tasks.is_demo` via `runId` and applies the configured platform demo cap (record usage, don't charge workspace).
- `ContractGenerate`: keep `JobPayloads` IDs-only — store feedback in `task_messages` and pass nullable `UUID feedbackMessageId`.

### Open Decisions Added (`D-24`–`D-28`)
- `D-24`: Free Trial budget caps, expiry & anti-abuse eligibility (before Phase C / `K3-05`).
- `D-25`: BYOK master KEK KMS/Vault backend (linked to `D-15`, before staging).
- `D-26`: BYOK backup-provider UX (secondary user-owned key vs always pause).
- `D-27`: Approved cross-provider failover equivalence matrix.
- `D-28`: Checkpoint retention period for `run_checkpoints` & `agents_checkpoints` rows (linked to `D-16`).

### PR #25 (`C10`) & Policy Rule Confirmations (2026-12-29)
- **`C10-01` (PR #25 — `jobId`/`fence`):** **Confirmed.** Java derives `jobId` and `fence` from the run token; Python never receives them.
- **`C10-02` (PR #25 — server-owned checkpoint fields):** **Confirmed.** Java alone sets commits, changed files, check results, and `verified`; Python cannot self-report them.
- **`C10-03` (PR #25 — no API key in idempotency replay):** **Confirmed.** Java must **never** store API keys inside `internal_idempotency_keys` when replaying a failover response.
- **`C10-04` (drafts/briefings error):** **Confirmed.** Drafts and briefings have no run (no failover) and report a bad key as `LLM_UNAVAILABLE` for now *(refine to `BYOK_KEY_INVALID` when `ai.synforge.byok` lands in `K2-05`)*.
- **`POL_COMMAND_NOT_ALLOWED`:** **Confirmed.** Commands outside a grant's `allowedCommands` are denied with rule ID `POL_COMMAND_NOT_ALLOWED` (add to `policy.yaml` in `K2-02` alongside `POL_DEFAULT_DENY`). Grant path constraints (`allowPaths` / `denyPaths`) should also be enforced deterministically in `K2-02`.

## Action Items Created From M0 Decisions
- **Kush:** Add `risks` column (`jsonb NOT NULL DEFAULT '[]'`) to `work_contracts` (`D-12`, done on `dev` `V6`); update `POST /tasks/{id}/approve` to auto-open PR when `pr_enabled=true` (`D-08`, done in `openapi.yaml`); add explicit `POL_DEFAULT_DENY` fallback rule in `policy.yaml` (`C6-02`); add `/llm/*` & `/free-trial/status` endpoints + `BYOK_*`/`FREE_TRIAL_*`/`NO_COMPATIBLE_PROVIDER`/`CHECKPOINT_STALE` error codes to `contracts/openapi.yaml`; implement real `TaskMessages.answer`, `ApprovalRequests.status`, and `(jobId, fence)` checks (`C6-01`, `C6-04`).
- **Piyush:** Plan 3 sandbox base images (`Node.js`, `Java/Maven`, `Python`) plus static Docker/SQL checks for Phase 1 (`D-05`); keep `LLM_PROVIDER=fake` until `D-06` is decided; separate human-readable exclusion text from explicit path globs in `C3` (`C6-03`); include `C6-01` & `C6-04` in `common/port/` + `*PortContractTest`.
- **Shivam:** Close `D-06` in Phase 2 (before `P2-03`, based on available provider key/credits); confirm `D-23`, `D-15`, `D-16`, `D-17`, and `D-24`–`D-28` before their respective phase deadlines.
