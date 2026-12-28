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
| `D-06` | First real LLM provider | **Pending** | Decide by **2026-12-29** (before `P2-03`). Keep `LLM_PROVIDER=fake` meanwhile. | Shivam / Piyush |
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

## Action Items Created From M0 Decisions
- **Kush:** Add `risks` column (`jsonb NOT NULL DEFAULT '[]'`) to `work_contracts` (`D-12`) in a Flyway migration; update `POST /tasks/{id}/approve` to auto-open PR when `pr_enabled=true` (`D-08`) in `contracts/openapi.yaml` (`K0-03`); add explicit `POL_DEFAULT_DENY` fallback rule in `policy.yaml` (`C6-02`); implement real `TaskMessages.answer`, `ApprovalRequests.status`, and `(jobId, fence)` checks (`C6-01`, `C6-04`).
- **Piyush:** Plan 3 sandbox base images (`Node.js`, `Java/Maven`, `Python`) plus static Docker/SQL checks for Phase 1 (`D-05`); keep `LLM_PROVIDER=fake` until `D-06` is decided; separate human-readable exclusion text from explicit path globs in `C3` (`C6-03`); include `C6-01` & `C6-04` in `common/port/` + `*PortContractTest`.
- **Shivam:** Close `D-06` (first paid LLM provider) by **2026-12-29**; confirm `D-23`, `D-15`, `D-16`, `D-17` before their respective phase deadlines.
