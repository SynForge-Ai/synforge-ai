# SynForge AI — Parallel Team Workplan

> Companion to `docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md` ("the Reference"). The Reference says WHAT we build. This file says WHO builds WHAT, IN WHAT ORDER, and HOW WE PROVE it works. `§` numbers point to the Reference unless written as "Workplan §".
>
> **Team:** Piyush (AI execution), Kush (platform backend), Ayush (web client), Shivam (Technical Lead).
> **Starting point:** nothing is built (Reference header). **No fixed deadline:** a phase ends when its gate passes, not on a date.
> **All hour figures are provisional.** Re-estimate at every checkpoint.

### Read before starting

1. **The UX document has been compared with this plan.** The gaps found are covered by P4-05, K4-04, K4-05, A4-05, A5-04 and D-23. Shivam confirms them in M0 (D-04).
2. **The agent layer is Python (§9.8).** A LangGraph + LangChain service in `/agents` replaces the Java `agent/` and `llm/` modules. Piyush works in Java and Python.
3. **Parallel agents and complex workflows are V1 (§17.1).** Phases 0–6 are the MVP and run one role at a time. Phase 7 is V1.

---

## 0. Read This First: How We Parallelize One Repo

Four rules make parallel work safe:

1. **Every file has exactly one owner.**
2. **Developers meet only through frozen contracts:** OpenAPI, event and LLM JSON Schemas, database schema, and Java port interfaces.
3. **Every contract has a stand-in** (fake or mock) owned by the person who needs it.
4. **Real implementations are connected only at checkpoints.**

```
  Ayush (web)  ──HTTP + SSE (contracts/openapi.yaml, events/*.json)──►  Kush (platform)
                                                                           ▲  │
                                                       Java ports (common/port/)
                                                                           │  ▼
                                               Piyush (execution + runner)  ◄──internal HTTP──►  Piyush (agents/, Python)
```

### File Ownership Map (STRICT)

`J` = `server/src/main/java/ai/synforge`. `R` = `server/src/main/resources`. Tests in `server/src/test/java/ai/synforge/<package>` belong to the owner of `<package>`.

| Files / module | Owner | Responsibility | Others may | Integration requirement |
|---|---|---|---|---|
| `apps/web/**` (incl. optional `features/free-trial/**`) | **Ayush** | Whole web client, BYOK settings UI, optional Free Trial UI, generated types, mocks | Read | Matches `openapi.yaml`; no hand-written API types |
| `e2e/*.spec.ts`, `e2e/playwright.config.ts`, `e2e/sample-repos/**` | **Ayush** | Journeys and sample repositories | Read; run | Piyush requests sample-repo changes by issue |
| `J/common/**` except `common/port/**` | **Kush** | Errors, idempotency, paging, IDs | Import | Stable after M0 |
| `J/security`, `identity`, `github`, `project`, `employee`, `task`, `contract` | **Kush** | Auth, policy, GitHub, projects, hiring, tasks, contracts | Call only through ports | §11 endpoints |
| `J/review`, `controlroom`, `notification`, `usage`, `events`, `jobs`, `audit`, `byok` `[PROPOSED]`, `freetrial` `[PROPOSED]` | **Kush** | Review/delivery, Control Room, budgets, outbox/SSE, job queue, BYOK keys/config, isolated flag-gated Free Trial | Call only through ports | Port contract tests; `freetrial` removable without affecting `byok` |
| `J/orchestration`, `agentclient`, `tools`, `sandbox`, `evidence` | **Piyush** | Run pipeline, agent service client and internal API, tools, checks, Passport | Call only through ports | Port contract tests |
| `runner/**` (including `runner/images/`) | **Piyush** | Sandbox service | Read | `RunnerClient` is the only caller |
| `agents/**` (incl. `llm/` Common Gateway, `prompts/`, optional `free_trial/` metadata) | **Piyush** | LangGraph graphs, checkpointer, role subgraphs, Common LLM Gateway & adapters, prompts, Python tests, `Dockerfile`, `requirements.txt`, `.env.example` | Read | Talks to Java only through `contracts/internal.yaml` |
| `R/roles/**`, `R/rules/evidence.yaml`, `R/application-execution.yml` | **Piyush** | Role definitions, label rules, execution config | Kush reads role files for `/roles` | Role YAML schema frozen in M0 |
| `R/rules/policy.yaml`, `R/application.yml`, `R/db/migration/**` | **Kush** | Policy, app config, schema | Request changes by issue | Baseline schema frozen in M0 |
| `e2e/package.json` | **Ayush** | E2E and eval scripts | Piyush requests changes by issue | `eval` script defined in M0 |
| `server/pom.xml`, `J/SynForgeApplication.java`, `infra/**`, `.env.example`, `.gitignore`, `.github/workflows/ci.yml`, `deploy.yml` | **Kush** | Build, boot, local infrastructure, CI/CD | Request by issue; Kush answers within 1 working day | All known dependencies added in M0 |
| `.github/workflows/ai-eval.yml`, `e2e/ai-eval/**` | **Piyush** | AI evaluation | Read | Runs on prompt, role or model change |
| `J/common/port/*.java` (interfaces, records) | **Shivam approves**; authored by the consumer | The backend boundary | Propose by contract change request | Frozen |
| `J/common/port/fake/platform/**` | **Piyush** | Fakes of Kush's ports | Read | Pass the same contract tests as real code |
| `J/common/port/fake/execution/**` | **Kush** | Fakes of Piyush's ports | Read | Same |
| `contracts/openapi.yaml`, `contracts/fixtures/api/**` | **Kush** (Shivam approves) | REST contract and examples | Request change | Ayush regenerates types |
| `contracts/internal.yaml` | **Piyush** (Shivam approves) | Java ↔ Python API | Read | Both sides have contract tests |
| `contracts/events/**`, `contracts/llm/**`, `contracts/fixtures/runs/**`, `fixtures/passports/**` | **Piyush** (Shivam approves) | Event, LLM, run and Passport shapes | Request change | Ayush and Kush consume read-only |
| `SYNFORGE-WORKPLAN.md`, `AGENTS.md`, `DEVLOG.md`, `docs/**` (except devlogs and Reference updates by PR), `.github/CODEOWNERS`, PR template, `infra/scripts/check-ownership.sh` | **Shivam** | Process and architecture record | Propose by PR | Only Shivam ticks phase boxes |
| `docs/devlog/<name>.md` | **Each person** | Own log | Read | One file per person, so no conflicts |

`infra/scripts/check-ownership.sh` is the one exception inside `infra/**`.

**Proposed additions to the §4 layout** (confirm in D-14): `common/port/`, `evidence/PassportController.java`, an `ArtifactStore` implementation in `evidence/`, `application-execution.yml`, `docs/devlog/`.

### Database table ownership

Only the owner writes a table. Others read through a port.

| Writer | Tables |
|---|---|
| Kush | users, auth_identities, email_codes, sessions, workspaces, memberships, onboarding_profiles, github_connections, repositories, webhook_deliveries, projects, project_analyses, knowledge_entries, ai_employees, employee_project_access, permission_grants, tasks, task_participants, task_messages, task_state_history, work_contracts, contract_criteria, activity_events, commits, approvals, review_comments, pull_requests, notifications, notification_preferences, push_subscriptions, usage_records, spending_limits, role_templates, jobs, outbox_events, idempotency_keys, internal_idempotency_keys, audit_logs; `workflow_templates` (V1); `[PROPOSED]` `llm_provider_credentials`, `workspace_llm_configs` (`V9`), `free_trial_allocations`, `free_trial_providers` (`V10`, isolated) |
| LangGraph checkpointer (Python, `agents_checkpoints` schema, `synforge_agents` user) | Transient graph state (`thread_id = runId`, pending interrupts); never holds API keys or tokens (§9.10) |
| Piyush | run_steps, tool_calls, handoffs, task_findings, check_results, artifacts, trust_passports, passport_items, evidence_links; `node_runs` (V1); `[PROPOSED]` `run_checkpoints`, `llm_provider_transitions` (`V9`) |
| Split: `task_runs` | Kush inserts the row (incl. immutable `execution_mode`, `funding_source`, `credential_id` `[PROPOSED]`). Piyush alone updates `status`, `stage`, `head_commit_sha`, `checkpoint`, `latest_checkpoint_id`, `active_provider`, `active_model`, `error_code`, timestamps. `ActivityLog` (Kush) alone updates `last_seq` |

### Contract Freeze (Milestone 0 — Non-Negotiable)

Nobody starts Phase 1 until all of these are merged and Shivam has tagged `contracts-v1`.

| # | Contract | Source | Location | Author |
|---|---|---|---|---|
| C1 | Every §11.2 endpoint with request, response, errors (`/push/subscriptions` marked `[V1]`, not built) | §11, §14.4 | `contracts/openapi.yaml` | Kush |
| C2 | SSE envelope and every §11.3 event type | §11.3 | `contracts/events/*.json` | Piyush |
| C3 | Contract draft, final report, hand-off, role definition schemas (Pydantic models must match) | §9, §19.C | `contracts/llm/*.json` | Piyush |
| C4 | Passport JSON | §19.E | `contracts/llm/passport.json` | Piyush |
| C5 | Full schema from §6 as Flyway baseline | §6 | `R/db/migration/` | Kush |
| C6 | Java ports (table below) | §14.2 | `common/port/` | Consumers |
| C7 | Job types and payloads | §14.3 | `common/port/JobPayloads.java` | Piyush and Kush, each for jobs they handle |
| C8 | Error codes, state machine transitions, evidence labels | §8, §14.4, §7 | OpenAPI enums, `common/port/` | Kush |
| C9 | Route list and shared UI component props | §12 | `apps/web/src/app/router.tsx`, `shared/ui/` | Ayush |

§11 gives request and response summaries, not every field. **M0 must write out every field.** A schema left as a bare `object` is not frozen.

| C10 | Java ↔ Python API: `/draft-contract`, `/briefing`, `/runs/{id}/start`, `/resume`; `/internal/budget/reserve`, `/settle`, `/internal/tools`, `/internal/events` | §9.8 | `contracts/internal.yaml` | Piyush |

C10 sits entirely inside Piyush's track, so it never blocks Kush or Ayush. They still see only the Java ports and the public API.

#### Java ports

**Implemented by Kush, consumed by Piyush** (fakes owned by Piyush):

| Port | Operations |
|---|---|
| `JobQueue`, `JobHandler` | enqueue, claim, heartbeat, complete, fail; writes carry the `fence` value |
| `ActivityLog` | `append(runId, employeeId, type, stage, payload, jobId, fence) → seq` (checks active job `fence`; event and outbox in one transaction) |
| `BudgetService` | `reserve(scope, estimate)`, `settle(scope, reservationId, actual, usage)`, `release(scope, reservationId)` (checks `workspace` + `run` scope; `NOT_FOUND` on mismatch) |
| `TaskTransitions` | `transition(taskId, expectedVersion, toState, actor, reason)` for API/user calls; worker overload includes `(jobId, fence)` |
| `RunContextReader` | approved contract and hash, employee, grants, project commands, rules, unread guidance, pause/cancel/stop flags |
| `PolicyEngine` | `authorize(actor, action, resource) → allowed / denied(ruleId) / needsApproval(ruleId)` (fallback rule `POL_DEFAULT_DENY`; deterministic path globs for exclusions) |
| `RepositorySource` | credential-free archive of a base commit |
| `CommitService` | `commit(runId, patch, message) → sha` |
| `CiLogReader` | redacted, size-capped CI logs |
| `EventPublisher` | publish workspace events (for example `passport.issued`) through the outbox |
| `ApprovalRequests` | raise a permission or budget approval; `status(approvalId)` (returns immutable record) |
| `TaskMessages` | post a question (`ask_user`), mark guidance consumed; `answer(taskId, questionId)` (returns `Optional` / nullable record) |
| `AuditLog` | record denied tool calls and other audited actions |

**Implemented by Piyush, consumed by Kush** (fakes owned by Kush):

| Port | Operations |
|---|---|
| `ContractDrafter` | `draft(request, projectContext, roles, feedback) → ContractDraft` |
| `ProjectAnalyzer` | `analyze(archive, commands) → briefing, buildResult, testResult, limitations` |
| `ResultReader` | summary, diff, files, checks, warnings, headSha |
| `CollaborationService` | read hand-offs, findings and active steps; resolve a finding |
| `PassportService` | current version, unverified items, per-employee evidence stats, `seal(taskId, approvalId)` |
| `ArtifactStore` | put, get, signed URL, delete |
| `HealthProbe` | LLM circuit state, runner capacity |

**Switching fakes:** `synforge.fake.platform=true` (Piyush) and `synforge.fake.execution=true` (Kush). Startup must fail if either is true outside `local` or CI.

**Contract tests:** each port has one abstract test in `server/src/test/java/ai/synforge/common/port/`. The fake and the real class both extend it. This stops fakes drifting from reality.

#### Changing a frozen contract

1. Open an issue labelled `contract-change`: what, why, who is affected, old and new example.
2. Shivam answers within 1 working day.
3. One PR changes only the Reference, the contract, its fixtures and contract test. Then tag `contracts-vN`.
4. Each affected owner updates their own code in their own PR.
5. Prefer **additive** changes (new optional field). A breaking change keeps the old form until the next checkpoint.
6. While waiting, continue on the old contract. Nobody stops.

### Decisions to confirm in Milestone 0

The default applies if nothing else is agreed, so no work waits on a discussion.

| ID | Question or inconsistency | Decision / Proposed default | Needed by |
|---|---|---|---|
| D-01 | Accept the §2 stack (all `[PD]`)? | **Accepted** (note `shadcn/ui` & `Tree-sitter` in `docs/ADRs.md`) | M0 (Done) |
| D-02 | LangChain/LangGraph | **Resolved by the Reference:** Python service (§9.8) | — |
| D-03 | Parallel agents and workflows | **Resolved by the Reference:** V1 (§17.1), Phase 7 | — |
| D-04 | Compare this plan with the UX document | **Checked (Done):** core UX covered; 4 minor deferred/UI checks logged in `docs/ADRs.md` | M0 (Done) |
| D-05 | Supported project stacks (A6, `[TBD]`) | **Decided:** 3 images — Node.js (JS/TS/React/Next.js/Node), Java/Maven (Spring Boot), Python (FastAPI) + static Docker/SQL checks; live DB containers deferred | Phase 1 (Done) |
| D-06 | LLM provider, models, data terms | **Deferred to Phase 2:** choose whichever approved provider key is available before `P2-03` (`fake` stays on meanwhile) | Before P2-03 starts |
| D-07 | §11.1 sends workspace in `X-Workspace-Id`, but browser `EventSource` (§2) cannot set headers | **Accepted:** SSE URLs take `?workspaceId=`, checked against membership | M0 (Done) |
| D-08 | §3.4 opens a PR on approval; §11 has a separate `POST /pull-request` | **Decided (Option B):** `POST /tasks/{id}/approve` auto-opens PR when `pr_enabled=true` (patch download if `false`); keep `/pull-request` for retry | M0 (Done) |
| D-09 | §19.C shows participants in the contract; the §9.4 draft schema has none | **Accepted (Option A):** Store `plan.participants`, include in hash, mirror to `task_participants` | M0 (Done) |
| D-10 | §19.D stop-all blocks job claims per workspace, but `jobs` has no `workspace_id` | **Done on `dev`:** added in `K0-02` baseline and filtered in claim query | M0 (Done) |
| D-11 | §19.A needs a run-scoped grant; `permission_grants` has no expiry | **Accepted (Option A):** `constraints = {"runId": …}`; policy rejects after run ends | M0 (Done) |
| D-12 | §9.4 returns `risks`; `work_contracts` has no column | **Decided (Option B):** add `risks` column (`jsonb NOT NULL DEFAULT '[]'`) to `work_contracts` via Flyway migration before `contracts-v1` | M0 (Done) |
| D-13 | No documented way to get `runId` after reload, or the patch when PRs are off | **Accepted (Option A):** Task detail has `currentRunId`; result has `patchUrl` | M0 (Done) |
| D-14 | New locations listed under the ownership map; web mock library | **Accepted (Option A):** Accept; MSW for web mocks | M0 (Done) |
| D-15 | Hosting, runner technology, Worker→Runner protocol (`[TBD]`) | HTTPS with mutual TLS; `runc` locally, gVisor in staging | Phase 3 (protocol), Phase 6 (hosting) |
| D-16 | Retention periods, legal review | 90-day logs; legal review before real users | Phase 6 |
| D-17 | Pricing (`[TBD]`) | Pricing page says it is not decided; no payments | Phase 5 |
| D-18 | §9.8 uses a per-run token, but drafting and briefing have no run | **Accepted (Option A):** Short-lived service token signed by Java for those two calls | M0 (Done) |
| D-19 | §9.8 does not say how Python learns of pause, stop, cancel or new guidance | **Accepted (Option A):** Each budget-reserve response carries control state and unread guidance | M0 (Done) |
| D-20 | §9.8 lists no internal call for hand-offs and findings, which Java stores | **Accepted (Option A):** Send them as typed `/internal/events`; Java persists them | M0 (Done) |
| D-21 | Role files: §4 lists them in `server/.../resources/roles` and in `agents/roles` | **Accepted (Option A):** YAML definitions stay in `server/` (passed to Python at run start); `agents/roles` holds subgraph code; prompts live in `agents/prompts` | M0 (Done) |
| D-22 | §3 and §14.2 still show the Java worker calling the LLM | **Accepted (Done):** §3 & §14.2 updated to match §9.8 | M0 (Done) |
| D-23 | The UX document asks to notify the user when a decision is needed; push is V1, so a closed app gets nothing | Send email as well as in-app for pending approvals and results ready for review (K4-05) | Phase 4 start |
| D-24 | Free Trial budget caps, expiry & anti-abuse eligibility (§24.5) `[PROPOSED]` | `[TBD]` before enabling `SYNFORGE_FREE_TRIAL_ENABLED=true` | Phase C (`K3-05`) |
| D-25 | BYOK master KEK backend (`BYOK_KEK_PROVIDER`: KMS vs Vault) (§24.5) `[PROPOSED]` | `[TBD]` (linked to hosting `D-15`; `local` rejected outside `local` profile) | Before staging |
| D-26 | BYOK backup-provider UX: secondary *user-owned* backup key or always pause (§24.5) `[PROPOSED]` | `[TBD]` (BYOK **never** falls back to SynForge keys either way) | Phase 2 (`K2-05`) |
| D-27 | Approved cross-provider failover equivalence matrix (`provider`, `model` pairs) (§24.5) `[PROPOSED]` | `[TBD]` (must match tool-calling, structured output & context window) | Phase C (`K3-05`) |
| D-28 | Checkpoint retention period for `run_checkpoints` & `agents_checkpoints` rows (§24.5) `[PROPOSED]` | `[TBD]` (linked to `D-16`) | Phase 6 |

### Git Discipline

```
main                              ← protected default branch, always builds, always demoable
dev                               ← integration branch (PRs from personal branches target dev, then dev → main)
├── piyush                        ← ONLY branch for Piyush (AI execution)
├── kush                          ← ONLY branch for Kush (platform backend)
├── ayush                         ← ONLY branch for Ayush (web client)
└── shivam                        ← ONLY branch for Shivam (process, docs, lead)
tags: contracts-v1, cp1 … cp6
```

- **Commits:** `<name>(<task-id>): message`, for example `kush(K2-04): hash contract content`.
- **Size:** merge small PRs often (aim for under about 400 changed lines, excluding generated files). Fakes keep unfinished integration switched off, so merging early is safe.
- **One branch per person:** everyone must work **only** on their own existing branch (`piyush`, `kush`, `ayush`, or `shivam`). Do not create new branches, and never commit directly to `dev`, `main`, or another person's branch. For contract changes, open a PR from your own branch labelled `contract-change` (Shivam approves).
- **Branch protection on `main` (and recommended on `dev`):** PR required, CI green, no force push, no direct push.
- **Ownership rule:** a PR touches only its author's files. CI runs `check-ownership.sh`, which reads the owner from the branch name (`piyush`, `kush`, `ayush`, `shivam`).
- **Review:** Shivam reviews. If he has not responded in 1 working day, another developer may approve an **own-files-only** PR with green CI; Shivam reviews it afterwards.
- **Always Shivam (or the delegate he names before being away):** `common/port/`, `contracts/`, migrations, `security/`, `tools/`, `runner/`, `rules/*.yaml`.
- **Merge strategy:** PR from your personal branch → `dev` (and `dev` → `main` when stable). Rebase/sync your branch onto `dev`/`main` daily; if using squash merge, sync/reset your personal branch onto `dev`/`main` after each merge to avoid duplicate-commit conflicts.
- **Conflicts:** you resolve conflicts in your files. A conflict in someone else's file means a rule was broken: drop your change to it and open an issue.
- **Checkpoint order:** contracts → Kush → Piyush → Ayush. This is the order for *connecting*, not for developing.

### Working With Your AI

1. Start every session by giving the assistant `AGENTS.md` and your prompt from Workplan §6.
2. Name the task ID you are on. One task per session.
3. Tell it to **stop and report** if a change is needed outside your files. Approve no such edit.
4. Read the diff before committing. Check `git diff --name-only` against the ownership map.
5. It must not invent endpoints, fields, tables or dependencies.
6. It must run the task's tests and show real output. "Should pass" is not a result.
7. Never paste secrets or real customer code into an assistant (§16, §18).

---

## 1. Personas & Tracks

| | **Piyush — Execution** | **Kush — Platform** | **Ayush — Web** | **Shivam — Lead** |
|---|---|---|---|---|
| Language | Java, Python | Java, SQL | TypeScript, React | All, mostly review |
| Modules | orchestration, agentclient, tools, sandbox, evidence, runner, agents/, roles | security, identity, github, project, employee, task, contract, review, controlroom, notification, usage, events, jobs, audit, schema, infra | all of `apps/web`, E2E journeys, sample repos | contracts approval, gates, process files |
| Key deliverables | Six employees that work safely; verified, signed Passport | All §11 APIs, data, GitHub, live events, deploy | Every §12 screen, desktop and phone | Passed gates and a releasable `main` |
| Tests independently with | `fake` LLM, fake platform ports | Testcontainers, fake execution ports, mock GitHub server | mocks and fixtures | Checkpoint scripts |
| Must NOT modify | platform packages, schema, `apps/web`, `pom.xml` | execution packages, `runner/`, roles, prompts, `apps/web` | `server/`, `runner/`, `contracts/` | Other people's implementation |
| Runtime dependencies | Kush's ports (faked) | Piyush's ports (faked) | Kush's API (mocked) | None that block others |
| Definition of done | Contract and unit tests pass; attack fixtures blocked; no credential in sandbox | Success, 401, cross-tenant and validation tests per endpoint; matches OpenAPI | Loading, empty, error, confirm states; phone and desktop; no API types by hand | Gate checklist signed |

Assignments can be swapped between Piyush, Kush and Ayush **before M0 ends** to fit skills. After that, ownership moves only by a PR to the ownership map.

### How the tracks stay independent

- **Ayush** needs only `openapi.yaml`, event schemas and fixtures. He builds every screen with `VITE_USE_MOCKS=true`.
- **Kush** needs only his database and the execution ports, which he fakes himself.
- **Piyush** needs only the platform ports, which he fakes himself, and the `fake` LLM provider. He needs no web client, login or GitHub.
- **Nobody needs Shivam to write code** to start or finish a task.

### Complete dependency map

| Dependency | Why unavoidable | Stand-in during development | Real connection |
|---|---|---|---|
| Ayush → Kush: REST and workspace events | UI shows platform data | MSW handlers from `fixtures/api/` | CP1–CP5 |
| Ayush → Piyush: run events, Passport shape (served by Kush and Piyush APIs) | UI shows run progress and evidence | Recorded streams in `fixtures/runs/`, `fixtures/passports/` | CP3, CP4 |
| Kush → Piyush: analysis, contract draft, result, collaboration and findings, Passport, artifacts, health | Platform starts and reads AI work | `fake/execution/` | CP1, CP2, CP4, CP5 |
| Piyush → Kush: jobs, events, budget, state, grants, policy, repository, commits, CI logs | Runs must respect platform rules | `fake/platform/` (in memory) | CP1, CP3, CP4 |
| Ayush ↔ Piyush: sample repositories | Demo and evaluation need them | Piyush uses a tiny repo in his test resources until Ayush's are merged | CP3 |

Piyush never calls the web client. The web client never calls Piyush's code directly.

### Workload comparison (provisional hours)

| Phase (implementation + testing hours) | Piyush | Kush | Ayush | Shivam impl. | Shivam lead and review |
|---|---|---|---|---|---|
| 0 Foundation | 38+7 | 50+8 | 24+5 | 7+1 | 30 |
| 1 Core platform | 86+34 | 78+32 | 58+17 | 0 | 30 |
| 2 Employees and contracts | 44+17 | 66+29 | 72+22 | 0 | 30 |
| 3 Execution | 106+52 | 50+21 | 56+22 | 0 | 40 |
| 4 Collaboration and trust | 98+42 | 76+32 | 72+24 | 0 | 45 |
| 5 Complete product | 34+13 | 60+23 | 102+31 | 0 | 30 |
| 6 Release | 28+42 | 46+36 | 30+28 | 12+2 | 35 |
| **Implementation** | **434** | **426** | **414** | **19** | — |
| **Testing** | **207** | **181** | **149** | **3** | — |
| **Leadership and review** | — | — | — | — | **240** |
| **MVP total** | **641** | **607** | **563** | **262** | |
| MVP tasks | 30 | 30 | 28 | 4 | |
| Phase 7 (V1), extra | 102 | 65 | 78 | 0 | about 30 |
| Integration complexity | High (Java, Python, runner) | High (web, execution, GitHub) | Medium | — | |
| Risk and uncertainty | High | Medium | Low to medium | — | |

Shivam writes about 5% as much implementation code as any developer. Piyush's track is now the longest: if it slips, the first task to hand over is `runner/` (to Kush, by ownership-map PR before Phase 1 starts).

- At about **20 hours per week** per developer, the MVP is about **32 weeks**, including testing but not leave, exams or checkpoint rework. With the buffer below, Piyush's track is about 798 h, or **40 weeks**. This is large. If it is too long, cut scope at the M0 review (Workplan §5, "Scope changes"), not by dropping tests.
- Piyush's track has the most uncertainty (agent behaviour, sandbox security). Add a 30% buffer to Phases 3 and 4 and 20% elsewhere.
- Shivam's leadership time is extra to his small implementation time.

### Independence validation

| Scenario | Can the others continue? | Why | What honestly waits |
|---|---|---|---|
| Piyush away 3 working days | Yes | Kush uses `fake/execution/`; Ayush uses fixtures | A checkpoint that needs his code |
| Kush away 3 working days | Yes | Piyush uses `fake/platform/`; Ayush uses MSW. Dependencies and schema were set in M0 | A new shared dependency or migration (the developer opens the PR, Shivam approves); the checkpoint |
| Ayush away 3 working days | Yes | Backend tracks verify by API and integration tests | UI part of the checkpoint |
| Can all three build and test without Shivam coding? | Yes | Shivam has no task on any build path | Contract changes need his approval; 1-day limit and delegate apply |
| Progress without editing each other's files? | Yes | One owner per file, including `pom.xml`, config, schema and devlogs | — |

M0 is the one joint phase. Absence during M0 delays the freeze, so schedule it when all four are available.

---

## 2. Milestone Roadmap

| Phase | Name | Objective | Developers | Outcome | Checkpoint | Completion criteria |
|---|---|---|---|---|---|---|
| 0 | Foundation and freeze | Contracts, stand-ins, environments | All | Everyone runs their slice alone | M0 gate | `contracts-v1` tagged |
| 1 | Core platform | Sign in, connect GitHub, analyse a repository | P, K, A | Real briefing of a real repository | CP1 | Briefing matches the repository |
| 2 | Employees, tasks, contracts | Hire, set limits, approve a plan | P, K, A | Approved, hashed Work Contract | CP2 | No run without approval |
| 3 | Execution engine | One Software Engineer does real work | P, K, A | Live, controllable, tested code change | CP3 | Controls and budget hold |
| 4 | Collaboration, trust, delivery | Six employees, Passport, review, PR | P, K, A | Full loop to human merge | CP4 | §21.2 journey passes |
| 5 | Complete product | Dashboard, Control Room, website, phone | P, K, A | Every §12 screen live | CP5 | No mocks left |
| 6 | Hardening and release | Security, reliability, deploy | All | Production release | CP6 | All §21 checks pass |
| 7 | V1: parallel and workflows | §17.1, PWA, push | P, K, A | Parallel agents and user workflows | CP7 | §17.1 tests pass |

Order follows real dependencies. The First-Day **demo** is in Phase 4, not Phase 2, because §19.A runs it through contract, sandbox, checks and Passport. Phase 2 ships hiring with the demo skipped, which §19.A allows.

**Status labels:** NOT STARTED · IN PROGRESS · BLOCKED · READY FOR INTEGRATION · IN TESTING · COMPLETE

### Status board (only Shivam edits)

| Phase | Status | Gate date | Notes |
|---|---|---|---|
| 0 | COMPLETE | 2026-12-30 | `contracts-v1` tagged on `main` (`c9b8043`, PR #32 from `dev` `48657a6`). All C1–C10 contracts, `V1`–`V8`, BYOK/Free Trial OpenAPI (PR #29), and generated web types (PR #31) merged. Follow-up: `S0-01`/`S0-02` (`CODEOWNERS`, PR template, `check-ownership.sh`, branch protection). |
| 1 | IN PROGRESS | | Unlocked by `contracts-v1` (`2026-12-30`). Team may start `P1-01`–`P1-05`, `K1-01`–`K1-05`, `A1-01`–`A1-04`. |
| 2 | NOT STARTED | | |
| 3 | NOT STARTED | | |
| 4 | NOT STARTED | | |
| 5 | NOT STARTED | | |
| 6 | NOT STARTED | | |
| 7 (V1) | NOT STARTED | | |

### Phase completion gate (applies to every phase)

- [ ] All assigned tasks merged
- [ ] Each owner's module tests pass
- [ ] Contract tests pass for fakes **and** real implementations
- [ ] Checkpoint script passes with fakes off (from Phase 1)
- [ ] No open critical or high bug
- [ ] The phase's workflows work end to end
- [ ] Demonstrated live to the team
- [ ] Devlogs up to date
- [ ] Shivam approves and tags `cpN`

### How every checkpoint is run

1. **Entry:** each owner marks tasks READY FOR INTEGRATION and posts test output.
2. **Connect:** Kush turns fakes off; Ayush sets `VITE_USE_MOCKS=false` for the flows in that checkpoint.
3. **Test:** Shivam runs the script; developers watch their own logs.
4. **Failures:** Shivam assigns each bug to **the owner of the failing side**, decided by checking the frozen contract. If the contract itself is ambiguous, Shivam decides and runs a contract change.
5. **Timebox:** 2 working days. Unfinished items go back to their owner; fakes are switched back on for that item so others keep moving.
6. **Look-ahead:** a developer who has finished may start next-phase tasks on fakes. Gates still close in order.

---

## 3. Milestone-by-Milestone Detail

**How to read every task row:** what must exist first = the frozen contracts in that phase's *Dependencies* line; **Stand-in** = the fake or mock used instead of another person's code, so every task can continue independently; what integration needs = that phase's checkpoint. **h** = implementation + testing hours.

### MILESTONE 0 — Phase 0: Project Foundation

**Status:** COMPLETE (2026-12-30 — tagged `contracts-v1` on `main` `c9b8043`; `S0-01`/`S0-02` follow-up noted)
**Objective:** repository, environments, contracts and stand-ins.
**Product outcome:** no user features. Three people can now build in parallel.
**Features:** repository layout (§4), local infrastructure (§20.2), CI, frozen contracts.

**Order inside M0:** K0-01 merges first, in the first few days, because Java work needs the build. Schema work (P0-01, K0-03) and Ayush's scaffold can start at once.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P0-01 | Event, LLM, hand-off, role and Passport schemas in `contracts/events/`, `contracts/llm/` | Reference only | Sample documents validate | 10+1 |
| P0-02 | Platform ports he consumes and their in-memory fakes, with abstract contract tests | Reference §14.2 | Fakes pass contract tests | 12+3 |
| P0-03 | `runner/` scaffold with health endpoint; one base image per D-05 stack in `runner/images/` | None | Runner starts locally | 8+1 |
| P0-04 | `contracts/internal.yaml` (C10); `agents/` scaffold: FastAPI `app.main:app`, `tests/`, `requirements.txt`, `.env.example` | Reference §9.8 | Service starts; `pytest` runs | 8+2 |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K0-01 | `server/pom.xml` with all §2 dependencies, `SynForgeApplication` (`api`/`worker` profiles), `.env.example`, `infra/docker-compose.yml`, `ci.yml`, `/health/live` and `/health/ready` | None | Quick Start steps up to `health/ready` work; CI green | 12+2 |
| K0-02 | Full §6 schema as Flyway baseline, including D-10 | None | Migrates an empty database | 8+2 |
| K0-03 | `contracts/openapi.yaml` for all §11.2 endpoints with examples in `fixtures/api/` | None | Lints; every response fully typed | 18+1 |
| K0-04 | Execution ports he consumes, their fakes and contract tests | Reference §14.2 | Fakes pass contract tests | 8+2 |
| K0-05 | Checkpoint schema and `synforge_agents` database user, `agents` service in compose, `agents` and `runner` jobs in `ci.yml` (`runner` job after P0-03) | Scaffold path from §20.4 | Agent user cannot read platform tables | 4+1 |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A0-01 | Vite + React + TS + Tailwind scaffold, `router.tsx` with every §12 route, `PublicLayout`, `AppLayout`, `MobileNav`; npm scripts `dev`, `lint`, `typecheck`, `test`, `build`; `e2e/package.json` with `eval` | None | All routes render placeholders | 10+2 |
| A0-02 | `shared/ui/` primitives and `EvidenceBadge` (§6 bands) | None | Component tests pass | 8+2 |
| A0-03 | `shared/api/client.ts`, type generation, MSW setup with `VITE_USE_MOCKS` | `openapi.yaml` draft; hand-written `/me` example until it lands | `/me` served from a mock | 6+1 |

#### Shivam

| ID | Task and files | Done when | h |
|---|---|---|---|
| S0-01 | Protect `main`; `CODEOWNERS`, PR template, commit `AGENTS.md`, `DEVLOG.md` | A direct push is refused | 3+0 |
| S0-02 | `infra/scripts/check-ownership.sh`, called by `ci.yml`; checks owner from branch name (`piyush`, `kush`, `ayush`, `shivam`); a PR labelled `contract-change` may also change the Reference and its contract, fixtures and contract test | A cross-owner test PR fails | 4+1 |

**Leadership:** decide every open decision due in M0; compare with the UX document; review every contract; confirm each developer can start their slice; tag `contracts-v1`.

**Dependencies:** A0-03 uses Kush's OpenAPI as it grows; the hand-written example covers the gap.
**Testing:** CI green on all jobs; fakes pass contract tests; schema migrates.
**Independent deliverables:** each person's table above. **File ownership:** Workplan §0.

**Completion checklist**
- [x] Contracts C1–C10 merged and tagged (`contracts-v1`, PR #32, `c9b8043`)
- [x] Open decisions due in M0 recorded in `docs/` (`docs/ADRs.md`)
- [x] Piyush, Kush, Ayush each demo their slice running alone (verified via devlogs: `server` 154+4, `runner` 7, `agents` 66, `apps/web` 40 + build)
- [ ] CI and ownership check green *(follow-up: finish `S0-01`/`S0-02` — `CODEOWNERS`, PR template, `check-ownership.sh`, branch protection)*

**Demonstrable result:** three separate runnable skeletons.
**What can we do now that we could not before?** Start three streams of work that cannot block each other.

---

### MILESTONE 1 — Phase 1: Core Platform

**Status:** IN PROGRESS (started 2026-12-30, unlocked by `contracts-v1`)
**Objective:** a person can sign in, connect a repository and understand it.
**Product outcome:** Start Free → sign-in → onboarding → GitHub → project briefing.
**Features:** three sign-in methods, sessions, CSRF, workspaces, skippable onboarding, GitHub App install and revoke, webhooks, repository picker, sample project, analysis, app shell and navigation.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P1-01 | `runner/`: `SandboxController`, `ExecService`, `OutputLimiter`; CPU, memory, PID, disk limits; no egress except registry proxy | None | Command runs, times out, is killed with its process tree | 30+12 |
| P1-02 | `sandbox/RunnerClient`: create, upload, exec, diff, destroy | Local runner | Integration test; no orphan sandbox | 14+6 |
| P1-03 | `ProjectAnalyzer`: detect stack, run build and tests, report limitations | Archive from fake `RepositorySource` | Correct results for healthy, failing-build and no-tests repos | 14+5 |
| P1-04 | `agents/llm/`: LangChain chat model interface, `fake` model, Pydantic validation with one repair, timeout and retry | Recorded responses | Invalid output gets one repair, then fails | 16+6 |
| P1-05 | `agentclient/`: `AgentServiceClient`, `/internal/*` endpoints with token checks and idempotency keys | Stub Python responses; fake platform ports | Contract tests pass on both sides; bad token refused | 12+5 |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K1-01 | `security/`: sessions, CSRF, CORS, headers, `RateLimiter`; `common/ErrorHandler`, idempotency | None | Error shape matches §14.4 | 14+6 |
| K1-02 | `identity/`: OAuth (GitHub, Google), email code, `/me`, onboarding, workspaces, members, account delete request | Mailpit; mock OAuth | §11 auth endpoints pass | 18+7 |
| K1-03 | `jobs/`, `events/`, `audit/`: queue with lease and fence, `LeaseReaper`, outbox relay, `SseHub`, replay | Testcontainers | Real ports pass contract tests | 18+8 |
| K1-04 | `github/`: App auth, install, revoke, `/webhooks/github` HMAC, `/repositories`, `RepositorySource` | Mock GitHub server | Forged and duplicate webhooks rejected or ignored | 18+7 |
| K1-05 | `project/`: create, list, patch, analyze, briefing, `AnalysisJobHandler` | Fake `ProjectAnalyzer` | Sample and real project paths pass | 10+4 |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A1-01 | `guards.tsx`, `providers.tsx`, `/me` bootstrap, safe `?next`, error/offline states | MSW | 401 redirects; external `next` ignored | 12+4 |
| A1-02 | `features/auth`, `features/onboarding` (`OAuthButtons`, `CodeInput`, skippable wizard) | MSW | All methods and errors render | 14+4 |
| A1-03 | `features/github`, `features/projects` (`ScopeExplainer`, `RepoPicker`, `HealthBadge`, `LimitationList`), decline-GitHub path | Fixtures incl. failed build | Briefing shows limitations | 22+7 |
| A1-04 | `e2e/sample-repos/`: healthy, no tests, failing build, seeded bug, prompt-injection trap | None | Each behaves as labelled | 10+2 |

#### Shivam

**Leadership:** review security, GitHub and runner PRs; check no platform secret can reach the runner; weekly devlog review.

**Dependencies and frozen contracts:** C1, C5, C6 (`ProjectAnalyzer`, `RepositorySource`, `JobQueue`, `ActivityLog`).
**Testing:** auth and cross-tenant API tests; webhook signature tests; sandbox escape smoke tests; web component tests.
**Independent deliverables:** Piyush: analyser on local folders. Kush: APIs with fake analysis. Ayush: flow on mocks.
**File ownership:** packages named in the task rows; no shared file.

#### ✅ CHECKPOINT 1 — First integration

| Item | Detail |
|---|---|
| Integrating | Web ↔ identity/github/project (A, K); analysis job ↔ analyser and runner (K, P) |
| Ready beforehand | All Phase 1 tasks; test GitHub App and OAuth apps configured, plus a public URL (tunnel tool `[TBD]`) for webhooks (K) |
| Test | New account → skip one question → install app on a test repo → briefing. Repeat with failing-build repo. Revoke access |
| Who fixes | Owner of the failing side |
| Success | Real build and test results shown; revoke removes access; run passes twice |

**Completion checklist**
- [ ] All three sign-in methods work
- [ ] Briefing matches the repository
- [ ] Workspace B gets 404 for workspace A's resources
- [ ] No credential in the sandbox
- [ ] Gate approved, `cp1` tagged

**Demonstrable result:** sign in and get an honest briefing of your own repository.
**What can we do now that we could not before?** Real users can enter SynForge and connect real code safely.

---

### MILESTONE 2 — Phase 2: AI Employees, Tasks and Work Contracts

**Status:** NOT STARTED
**Objective:** hire, permit, limit, request work and approve a plan.
**Product outcome:** an approved Work Contract with cost estimate and cap. Nothing executes yet.
**Features:** six-role catalogue, hiring, First-Day introduction and configuration, permissions, spending limits, task composer, clarifying questions, contract drafting, editing, approval and rejection.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P2-01 | Six `roles/*.yaml` and versioned `agents/prompts/` | None | All six load and validate | 14+4 |
| P2-02 | `agents/`: `POST /draft-contract` and `/briefing`; Java `ContractDrafter` in `agentclient/` calls it; D-09 participants, estimate, clarifying questions | `fake` model | Valid draft or clear failure | 18+8 |
| P2-03 | Real model through LangChain, budget reserve and settle calls, secret redaction | Fake `BudgetService` | Same tests pass on fake and real model | 12+5 |
| P2-04 | `[PROPOSED]` Common LLM Gateway (`agents/llm/`): provider-neutral adapter interface (`fake`, Anthropic, OpenAI, Gemini), capability checks, normalized error taxonomy (`auth_invalid`, `rate_limited`, `timeout`, etc.), `SecretStr` + body-log ban + redacting exception handler, no `LLM_API_KEY` env outside `local`, fixed provider egress allow-list (or call Java `/internal/llm/complete` proxy after `contract-change`) (§9.9, §18.3) | `fake` adapter | Same contract tests pass across adapters; no provider coupling in graphs; zero secret leakage on errors/logs/checkpoints | TBD |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K2-01 | `employee/`: `RoleCatalog` seeds `role_templates` from the YAML; `/roles`, hire, list, rename, pause, remove, stats, First-Day state and complete | Role YAML files (read only); fixture roles until merged | Hiring grants nothing | 16+5 |
| K2-02 | `PermissionService`, `security/PolicyEngine`, `rules/policy.yaml` | None | Every §7 rule has a test, incl. `POL_ALLOW_GRANTED`; first `deny` or `request_approval` wins; default deny | 16+9 |
| K2-03 | `usage/`: `BudgetService` reserve/settle, limits, `/usage` | None | Concurrent reserve cannot exceed limit | 10+5 |
| K2-04 | `task/`, `contract/`: create, messages, `TaskStateMachine`, generate, edit, `CostEstimator`, hash, approve, reject | Fake `ContractDrafter` | Stale version gives 409; illegal transitions rejected; `contract_pending → draft` allowed | 24+10 |
| K2-05 | `[PROPOSED]` `V9__byok_and_execution_memory.sql` (BYOK/checkpoint tables + `task_runs`/`usage_records` cols; nullable `encrypted_key`/`wrapped_dek` for crypto-shred); `ai.synforge.byok` (AES-256-GCM + AAD envelope encryption, fail-closed `local` KEK guard, HMAC `request_hash`, `/llm/*` CRUD/validate + rate limits, per-call `status='active'` check halting revoked runs, never auto-revoke upstream key, `ExecutionModeSelector` locking `execution_mode`, Logback + exact-key redaction, Java LLM proxy if approved); fix `keyHint` regex (`-`/`_`) + `writeOnly: true` in `openapi.yaml` via `contract-change` (§6.7, §9.9, §18.3) | `local` KEK profile | 10-case BYOK security test matrix passes; `SYNFORGE_FREE_TRIAL_ENABLED=false` works end-to-end; zero silent fallback | TBD |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A2-01 | `features/employees`: hire, team, profile, `RoleCard`, `EmployeeCard` | Fixtures for six roles | All states render | 16+5 |
| A2-02 | `features/firstday`: stepper, demo-skipped path, `PermissionEditor`, limit input | MSW | Resumes from server step; widening access confirms | 18+6 |
| A2-03 | `features/tasks`: `TaskList`, `TaskComposer`, question and answer thread | MSW | 10–10,000 character rule enforced | 18+5 |
| A2-04 | `features/contracts`: `ContractView`, version history, edit, approve, reject | Contract fixtures | 409 reloads latest version | 20+6 |
| A2-05 | `[PROPOSED]` BYOK provider, model & encrypted API-key settings UI in `features/settings/` (`type="password"`, `autoComplete="off"`, clear form/state immediately after save, never use web storage/URL/query cache, displays `key_hint` only, validate & disconnect/rotate actions) | MSW | Never shows/stores plaintext key after save; clear BYOK error states | TBD |

#### Shivam

**Leadership:** review `PolicyEngine` line by line; review prompts and role limits; close D-06; check cost estimates are plausible.

**Dependencies and frozen contracts:** C1, C3, `ContractDrafter`, `BudgetService`, `PolicyEngine`.
**Testing:** state machine and policy unit tests; budget concurrency test; contract schema tests; form tests.
**Independent deliverables:** Piyush: drafts from a command-line test. Kush: whole lifecycle on a fake drafter. Ayush: whole flow on mocks.
**File ownership:** as listed.

#### ✅ CHECKPOINT 2 — Planning loop

| Item | Detail |
|---|---|
| Integrating | Web ↔ employee/task/contract (A, K); contract job ↔ drafter and role files (K, P) |
| Ready beforehand | All Phase 2 tasks; LLM key in local secret config |
| Test | Hire Software Engineer and QA → set access and limit → create task → answer question → ask for changes → approve v2 |
| Who fixes | Owner of the failing side |
| Success | Approved contract stored with hash |

**Completion checklist**
- [ ] All six roles hireable
- [ ] Limits and permissions enforced server-side
- [ ] Approval bound to version and hash
- [ ] Gate approved, `cp2` tagged

**Demonstrable result:** describe a task in plain words and approve the plan and price.
**What can we do now that we could not before?** Staff a team and agree exactly what will and will not be changed.

---

### MILESTONE 3 — Phase 3: Execution Engine

**Status:** NOT STARTED
**Objective:** one AI Software Engineer changes real code under control.
**Product outcome:** approved task → live timeline → tested change.
**Features:** pipeline stages 5–7 and 9 (§8), Tool Gateway, budget stop, live activity, guidance, pause, resume, stop, retries, crash recovery.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P3-01 | `orchestration/Orchestrator`, `RunJobHandler`: verify contract hash, sandbox at base commit, stages | Fake platform ports | Refuses mismatched hash | 14+6 |
| P3-02 | `agents/graphs/`: one `StateGraph` per run, Software Engineer subgraph (model ↔ tool node), context building, PostgreSQL checkpointer (`thread_id` = run ID) | `fake` model; stubbed `/internal` | Resumes from checkpoint; 3 identical calls marks stuck | 28+12 |
| P3-03 | `tools/ToolGateway`, `ToolRegistry`, the §9.5 tools for the Software Engineer (incl. `install_dependencies`); thin LangChain wrappers in `agents/tools/`; path and symlink normalisation | Fake `PolicyEngine` | Attack fixtures denied and recorded | 24+12 |
| P3-04 | `evidence/CheckRunner`: build, test, static analysis, secret scan, dependency audit in a clean sandbox; `ArtifactStore` | MinIO | A scan that did not run is `not_run` | 18+8 |
| P3-05 | Run limits (§8.1), pause, cancel, guidance, `needs_input`, budget stop; commit via `CommitService` | Fake platform flags | No orphan sandbox after cancel or crash | 12+8 |
| P3-06 | `ask_user` and approval waits with LangGraph `interrupt`; only Java calls `/resume`; no duplicate tool effect when a node re-runs; worker or agent service crash | Fake platform ports | Crash and resume tests pass | 10+6 |
| P3-07 | `[PROPOSED]` Execution Memory & Continuity (§9.10): save/load 12-field verified `run_checkpoints` via `/internal/checkpoints`, check `tool_calls` (`idempotency_key` + `request_hash`) before retry (no blind replay), rebuild context cleanly on cross-provider failover, strip all secrets/tokens from checkpoints | Fake platform ports + simulated crash | Kill after steps 1–3 & switch provider → completes steps 4–6 with zero duplicate mutating tool calls | TBD |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K3-01 | Run creation on approval, `/tasks/{id}/execute`, pause, resume, cancel; limit of 2 concurrent runs per workspace | Seeded rows | Two parallel calls create one run | 12+5 |
| K3-02 | `/runs/{id}`, `/events`, `/stream`: gap-free `seq`, `Last-Event-ID`, heartbeat, permission recheck | Events appended by a test | Killed connection loses and duplicates nothing | 14+7 |
| K3-03 | `RunContextReader`, `TaskTransitions` real implementations; `CommitService` in `github/GitService` | Contract tests | Real classes pass the same tests as fakes | 14+5 |
| K3-04 | `notification/`: rules for questions, budget, failures; list, read, preferences | Outbox events from tests | Deduplicated by key | 10+4 |
| K3-05 | `[PROPOSED]` Execution Memory persistence (`/internal/checkpoints` with `(jobId, fence)` check, `llm_provider_transitions`) + isolated `V10__free_trial.sql` & `ai.synforge.freetrial` (`@ConditionalOnProperty synforge.free-trial.enabled=true`): Redis RPM/RPD/concurrency limits, ToS-compliant rotation, `Resilience4j` health, `/free-trial/status`, `/internal/llm/failover` (§6.7, §9.9, §9.10) | Fake Gateway + Redis Testcontainer | Disabling/removing `freetrial` leaves BYOK green; `429`/timeout rotates via checkpoint; BYOK never calls `freetrial` | TBD |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A3-01 | `shared/realtime/eventStream.ts`: resume, dedupe, poll fallback, stale banner | Mock stream replaying `fixtures/runs/` | Disconnect test passes | 14+7 |
| A3-02 | `features/timeline`: `RunTimeline`, step detail, command output, cost, connection state | Success, failure, paused fixtures | No invented percentages; agent text escaped | 22+8 |
| A3-03 | Guidance box, Pause, Resume, Stop with confirmation, question and budget prompts | MSW | Buttons follow task state | 10+4 |
| A3-04 | `features/notifications`: list, bell, deep links, preferences | MSW | Deep link opens the task | 10+3 |

#### Shivam

**Leadership:** security review of `tools/` and `runner/`; run attack fixtures himself; verify no credential in the sandbox; track token cost.

**Dependencies and frozen contracts:** C2, C6, C7.
**Testing:** timeout, cancel, pause, crash-resume; forbidden-path and injection tests; SSE replay.
**Independent deliverables:** Piyush: a full run on a local sample repo with fakes. Kush: controls and streams driven by scripted events. Ayush: timeline from recordings.
**File ownership:** as listed.

#### ✅ CHECKPOINT 3 — First real execution

| Item | Detail |
|---|---|
| Integrating | Run job ↔ all platform ports (P, K); timeline and controls ↔ run APIs (A, K) |
| Ready beforehand | Phase 3 tasks; sample repos connected; provider spending cap set |
| Test | Approve a bug-fix task (agent service running, D-19 controls live) → watch → add guidance → pause → resume. Second run: stop. Third: tiny budget. Fourth: injection-trap repo. Fifth: kill the worker mid-run |
| Who fixes | Owner of the failing side |
| Success | `POST /execute` without approval returns `422 CONTRACT_NOT_APPROVED`; a queued run exists after approval; tested commit in platform storage; nothing pushed to GitHub; all five behaviours correct |

**Completion checklist**
- [ ] Out-of-grant write denied and audited
- [ ] Run stops at budget
- [ ] Reload mid-run shows the full timeline
- [ ] Gate approved, `cp3` tagged

**Demonstrable result:** watch an AI employee fix a real bug and stop it at will.
**What can we do now that we could not before?** Get actual engineering work done, under control.

---

### MILESTONE 4 — Phase 4: Collaboration, Trust and Delivery

**Status:** NOT STARTED
**Objective:** specialists work together, evidence is produced, a human decides.
**Product outcome:** the complete loop from request to human merge.
**Features:** all six employees, hand-offs, fix rounds, Trust Passport, diff review, approve, request changes, reject, PR, merge, CI watching, First-Day demo and readiness checks, decision notifications.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P4-01 | Coordinator node and six role subgraphs in `agents/graphs/`; Java `HandoffService` stores hand-offs and findings (D-20); §19.C order, max 3 rounds, escalation, one writer | Scripted `fake` LLM | Seeded defect found, fixed, re-tested | 26+10 |
| P4-02 | Bug Hunter, QA, Security (`run_scan`), DevOps (`read_ci_logs`), Docs behaviour and path limits | Fake `CiLogReader` | Test-only and docs-only roles cannot write elsewhere | 24+10 |
| P4-03 | `EvidenceCollector`, `evidence.yaml`, attention flags (deleted or weakened tests); rebase and re-check job when the base branch moved (§8.1, `approved_result → queued`); a failed check is Not verified, never Checked | Recorded check results | Zero false "Proven" in the test set | 18+10 |
| P4-04 | `PassportBuilder`, `Signer`, `PassportController` (get, evidence URL, verify), `seal`, `ResultReader`, `PassportService` | Local key | Editing an artifact fails verification | 18+7 |
| P4-05 | One First-Day demo task for each of the six roles (Reference §9); the role YAML schema (P0-01) needs a field for it | Tiny repo in test resources | All six demo tasks run on the sample project | 8+3 |
| P4-06 | `HealthProbe`: LLM circuit state and runner capacity, needed by the K4-04 readiness checks | Fault-injecting fakes | Reports model or runner unavailable | 4+2 |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K4-01 | `review/`: result, approve, request changes, reject, comments; stale checks; acknowledgement | Fake `ResultReader`, `PassportService` | New commit gives `409 STALE_APPROVAL` | 18+8 |
| K4-02 | `PullRequestService`, `MergeService`: push `synforge/…` branch, PR body, idempotent create, verified-human merge, base-moved re-run, `pr_created → rejected` | Mock GitHub | No duplicate PR; merge only by permitted user | 22+10 |
| K4-03 | `pull_request`, `check_suite`, `workflow_run` webhooks; 15-minute reconciliation job; DevOps task creation (one open per branch); `CiLogReader` | Recorded webhook payloads | Nothing runs without approval | 12+4 |
| K4-04 | Collaboration and findings endpoints, resolve; First-Day demo endpoint with D-11 grant and platform-paid demo budget (§19.A); §19.A readiness checks (grant, recent analysis, known commands, sandbox image, limit above 0, model reachable) | Fake `CollaborationService`; fake `ContractDrafter`; fake `HealthProbe` | Demo grant expires with run; each failed check is listed with a fix | 14+6 |
| K4-05 | `notification/`: rules for pending approvals (including contracts) and results ready for review; email per D-23 | Outbox events from tests; Mailpit | One alert per decision, in-app and email, with a link to the task | 10+4 |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A4-01 | `features/collaboration`: participants, `HandoffList`, findings, resolve | Fixtures | Escalation is visible | 12+4 |
| A4-02 | `features/review`: Monaco side-by-side, phone unified view, `CheckSummary`, `DecisionBar` | Result fixtures | Approve disabled until fresh data and acknowledgement | 26+9 |
| A4-03 | `features/passport`: `PassportView`, evidence links, verify, required disclaimer line; sample Passport page from fixture | All-proven, mixed, failed fixtures | "Not verified" listed first; colour is not the only signal | 18+6 |
| A4-04 | PR and merge states; First-Day demo steps | MSW | Every delivery state renders | 10+3 |
| A4-05 | `e2e/sample-repos/`: code needed by the six demo tasks (P4-05) | None | Each demo task has something real to work on | 6+2 |

#### Shivam

**Leadership:** adversarial review of label rules and merge authority; try to force a false "Proven".

**Dependencies and frozen contracts:** C3, C4, `ResultReader`, `PassportService`, `CiLogReader`.
**Testing:** label rules, signature verification, stale approval, fix-loop limit, merge authorization.
**Independent deliverables:** Piyush: verified Passport file from a local run. Kush: review to merge on fake results. Ayush: review and Passport from fixtures.
**File ownership:** as listed.

#### ✅ CHECKPOINT 4 — Full feature loop

| Item | Detail |
|---|---|
| Integrating | Review ↔ result and Passport (K, P); delivery ↔ GitHub; web ↔ all of it |
| Ready beforehand | Phase 4 tasks; branch protection on the test repo |
| Test | §21.2 journey: two employees → demo → task → QA finding → fix → Passport → request changes → re-run → approve → PR → merge → sealed. Then one run per other role |
| Who fixes | Owner of the failing side |
| Success | Journey passes twice from a clean account; `/verify` true |

**Completion checklist**
- [ ] All six roles complete a task
- [ ] All six First-Day demos run
- [ ] A pending decision raises an in-app and email alert (D-23)
- [ ] No agent path can approve, merge or raise a limit
- [ ] Unverified and skipped work is visible
- [ ] Gate approved, `cp4` tagged

**Demonstrable result:** request to merged pull request with a signed Passport.
**What can we do now that we could not before?** Trust and ship AI work based on evidence.

---

### MILESTONE 5 — Phase 5: Dashboard and Complete Product Experience

**Status:** NOT STARTED
**Objective:** every remaining screen and journey.
**Product outcome:** the whole product on desktop and phone.
**Features:** website, Today, Work, Control Room with stop-all, Knowledge, Trust records, Settings, usage, account deletion, phone layouts. PWA and push are `[V1]` and excluded.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P5-01 | Honour workspace stop before every step and kill running commands | Fake flags | Stop halts within the current tool call | 4+2 |
| P5-02 | Evaluation sets for six roles in `e2e/ai-eval/`, `ai-eval.yml` | Sample repos | Baseline cost and success recorded | 22+8 |
| P5-03 | Apply project rules in context; run metadata (model, prompt and role version) | Fake `RunContextReader` | Recorded on every run | 8+3 |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K5-01 | `/dashboard/today`, `/work`, `/approvals`, permission and budget decisions | Seeded rows | Workspace scoped | 16+6 |
| K5-02 | `controlroom/`: snapshot, stop-all, resume | Fake `HealthProbe` | Claims blocked while stopped | 14+6 |
| K5-03 | Knowledge, settings, audit logs, track records `/trust/employees` | Seeded rows | Demo tasks excluded from stats | 18+6 |
| K5-04 | Account deletion and anonymisation, cleanup job, retention | Testcontainers | Code-derived artifacts purged | 12+5 |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A5-01 | `features/marketing`: home, how-it-works, employees, pricing (D-17), security (claims match behaviour) | Static | No sign-in needed | 18+4 |
| A5-02 | `features/dashboard` Today and Work area | MSW | Empty states give a next action | 18+5 |
| A5-03 | `features/controlroom`: `AgentBoard`, `SpendPanel`, `StopAllButton`, 1 s debounced refetch | Fixtures and mock stream | Phone shows status cards | 22+7 |
| A5-04 | `features/knowledge`, Trust pages, `features/settings` (`PermissionMatrix`, usage); permissions and project rules on `/projects/:id` | MSW | All confirm dialogs in §12.1 present; a project shows its permissions and rules | 28+8 |
| A5-05 | Phone pass on every screen (§12.3), phone approval card, accessibility | Mocks | Playwright phone profile passes | 16+7 |
| A5-06 | `[PROPOSED]` Optional `features/free-trial/` UI (quota/remaining usage banner, cleanly hidden when `GET /free-trial/status` returns 404/disabled) | MSW | App works cleanly with Free Trial off | TBD |

#### Shivam

**Leadership:** walk every §23 row and mark it done or missing; review website security claims; prioritise bugs.

**Dependencies and frozen contracts:** C1, C2, `HealthProbe`.
**Testing:** stop-all, cross-tenant sweep, responsive runs, AI evaluation.
**Independent deliverables:** as listed. **File ownership:** as listed.

#### ✅ CHECKPOINT 5 — Product complete

| Item | Detail |
|---|---|
| Integrating | Remaining screens ↔ APIs (A, K); stop-all and health ↔ execution (K, P) |
| Ready beforehand | All Phase 5 tasks |
| Test | Every §12 route on desktop and phone with `VITE_USE_MOCKS=false`; stop-all during two runs; full §13 flows |
| Who fixes | Owner of the failing side |
| Success | No mock or fake in any path; every §23 row checked |

**Completion checklist**
- [ ] Every screen live
- [ ] Stop-all works
- [ ] Phone journey works
- [ ] Gate approved, `cp5` tagged

**Demonstrable result:** a new visitor can use the entire product.
**What can we do now that we could not before?** Run and supervise an AI team from anywhere.

---

### MILESTONE 6 — Phase 6: Hardening and Release

**Status:** NOT STARTED
**Objective:** secure, reliable, deployed. No new features.
**Product outcome:** production release.
**Features:** security, failure handling (§22), performance, deployment, backup, monitoring.

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P6-01 | gVisor (`runsc`) runner images and isolation tests | Local host with gVisor | Egress, metadata, host file, fork bomb blocked | 12+16 |
| P6-02 | §22 failures: model down, invalid output, runner loss, agent service down, circuit breaker, plus `[PROPOSED]` cross-provider chaos failover test (kill Provider A after steps 1–3 → Provider B finishes steps 4–6 via `run_checkpoints`) | Fault-injecting fakes | Nothing marked done on failure; zero duplicate mutating tool calls | 12+18 |
| P6-03 | AI-module bugs from CP reports | — | No open critical or high | 4+8 |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K6-01 | Authorization matrix, injection and header checks, secret and dependency scanning in CI | Testcontainers | No critical or high findings | 6+16 |
| K6-02 | `infra/server.Dockerfile`, nginx (no SSE buffering), `deploy.yml` incl. the `agents` image on a private network, staging and production on the D-15 host, secrets | Local compose | Staging deploys from CI | 26+6 |
| K6-03 | Metrics, logs, alerts, backups, restore drill, k6 load test | Staging | p95 read < 500 ms; event delivery < 2 s at 100 streams | 14+14 |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A6-01 | Playwright journeys, desktop and phone | Staging or mocks | Pass twice from a clean account | 16+16 |
| A6-02 | Loading, error, offline audit; bundle and lazy loading; CSP compatibility | Mocks | No blank or dead states | 10+8 |
| A6-03 | Copy audit: nothing presents a Passport as proof of correctness | — | Disclaimer on every Passport | 4+4 |

#### Shivam

| ID | Task and files | Done when | h |
|---|---|---|---|
| S6-01 | `docs/runbooks/`: release, rollback, key rotation, incident | Rollback rehearsed by a developer | 8+0 |
| S6-02 | Smoke checklist and release sign-off record in `docs/` | Signed | 4+2 |

**Leadership:** release review, legal and data-terms follow-up (D-16), go or no-go.

**Dependencies:** hosting decision D-15 by the start of this phase; until then deploy work runs on local compose.
**Testing:** all of §21 and §21.1. **File ownership:** as listed.

#### ✅ CHECKPOINT 6 — Release

| Item | Detail |
|---|---|
| Integrating | Full system on staging, then production |
| Ready beforehand | Phase 6 tasks; production secrets; separate production GitHub App |
| Test | §21.1 eight checks, §21.2 journey, restore drill, rollback rehearsal |
| Who fixes | Owner of the failing side |
| Success | All pass on staging; production smoke test passes |

**Completion checklist**
- [ ] §21.1 all eight checks pass
- [ ] No critical or high findings
- [ ] Backup restored successfully
- [ ] Legal and data-protection review recorded before real users
- [ ] Shivam signs the release

**Demonstrable result:** SynForge running in production.
**What can we do now that we could not before?** Let real users delegate work to it.

---

### MILESTONE 7 — Phase 7 (V1): Parallel Agents and Workflows

**Status:** NOT STARTED. Starts only after CP6.
**Objective:** run independent work at the same time and let users define workflows (§17.1); add the other `[V1]` items, PWA and push.
**Product outcome:** faster multi-specialist tasks, reusable workflows, phone notifications.
**Features:** workflow graphs with `agent`, `check`, `condition`, `human_gate`, `join` nodes; up to 3 parallel nodes; builder; PWA; Web Push; `[PROPOSED]` individual AI employee interaction (targeted `task_messages` + isolated per-employee context, §17.1).

**First, freeze `contracts-v2`:** workflow endpoints (Kush), graph events (Piyush), graph JSON (Shivam approves), plus `[PROPOSED]` `targetEmployeeId`/`replyToMessageId` on `task_messages`/`Guidance` and `message.created` event (§17.1).

#### Piyush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| P7-01 | `agents/graphs/`: `Send` fan-out and join, at most 3 parallel nodes, budget and stop on every node | `fake` model, fixture graphs | Parallel nodes cannot exceed the contract cap | 24+12 |
| P7-02 | One branch and sandbox per writing node; merge in fixed order; one conflict attempt then `needs_input`; all checks re-run on the merged commit | Fake platform ports | Conflict escalates; branch results never count as Proven | 28+14 |
| P7-03 | `workflow_node` job handler, `node_runs`; orchestrator queues a node when its inputs finish | Fake `JobQueue` | Crash-resume leaves no lost node | 16+8 |
| P7-04 | `[PROPOSED]` Per-employee targeted guidance filtering & isolated thread context in `agents/graphs/`, plus read-only `EMPLOYEE_REPLY` turn (§17.1) | `fake` model, fake `TaskMessages` | Direct msg reaches only target employee; read-only reply cannot write or exceed budget | TBD |

#### Kush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| K7-01 | Migration: `workflow_templates`, `node_runs`, `run_steps.node_run_id` | None | Migrates from MVP schema | 4+2 |
| K7-02 | `GET/POST /workflows`, `GET /runs/{id}/graph`; reject cycles; named predicates; graph covered by `content_hash`; `human_gate` as `workflow_gate` approval | Fixture node rows | A gate cannot be skipped | 30+14 |
| K7-03 | `/push/subscriptions`, `PushSender`, dead-subscription cleanup | Mock push endpoint | Delivery test passes | 10+5 |
| K7-04 | `[PROPOSED]` Migration adding nullable `target_employee_id`, `reply_to_message_id` to `task_messages` + index; `?employeeId=`/`?scope=` filters on `/tasks/{id}/messages`; participant & workspace validation; per-recipient consumption (§17.1) | None | Non-participant rejected; existing `NULL` broadcast messages unchanged | TBD |

#### Ayush

| ID | Task and files | Stand-in | Done when | h |
|---|---|---|---|---|
| A7-01 | `features/workflows`: desktop builder at `/workflows` | MSW | Invalid graph shows the reason | 32+10 |
| A7-02 | Graph status view, read-only on phone | Graph fixtures | All node states render | 12+4 |
| A7-03 | Manifest, Workbox shell cache, install prompt, push subscribe | Mock endpoint | No token or code cached; approvals never queued offline | 14+6 |
| A7-04 | `[PROPOSED]` Per-employee chat selector & filtered thread view in task timeline / Control Room (§17.1) | MSW | User can message a single employee or broadcast without mixing threads | TBD |

**Shivam (leadership):** approve `contracts-v2`; review merge and budget logic.
**Dependencies and frozen contracts:** `contracts-v2`, C10 additions.
**Testing:** cycles rejected, merge conflict escalates, gate cannot be skipped, budget holds.
**Independent deliverables:** as listed. **File ownership:** Workplan §0; `features/workflows` is Ayush's.

#### ✅ CHECKPOINT 7 — V1

| Item | Detail |
|---|---|
| Integrating | Builder ↔ workflow API (A, K); node jobs ↔ graph execution (K, P); push (A, K) |
| Ready beforehand | All Phase 7 tasks |
| Test | Define a workflow → approve contract → two parallel nodes → join → human gate → Passport; repeat with a forced conflict; push on a real phone |
| Who fixes | Owner of the failing side |
| Success | All four §17.1 tests pass and the MVP journey still passes |

**Completion checklist**
- [ ] §17.1 tests pass
- [ ] §21.2 journey still passes
- [ ] Gate approved, `cp7` tagged

**Demonstrable result:** two specialists working at once, then one verified result.
**What can we do now that we could not before?** Run parallel AI work through a workflow you designed.

---

## 4. Testing Cheat Sheet

| Layer | Owner | Command | PASS condition |
|---|---|---|---|
| Web unit and component | Ayush | `cd apps/web && npm test` | Loading, empty, error, confirm states |
| Web static checks | Ayush | `npm run lint && npm run typecheck && npm run build` | Clean |
| Backend unit | Piyush, Kush | `cd server && ./mvnw test` | State machine, policy and label rules covered |
| API and database integration | Kush | `cd server && ./mvnw verify` | Success, 401, 403/404 cross-tenant, validation; constraints reject bad rows |
| Contract (mock-based) | Piyush, Kush | `./mvnw test -Dtest='*PortContractTest'` | Fake and real both pass |
| Agent service | Piyush | `cd agents && pytest` | Graph routing, resume after interrupt, no tool bypass |
| Runner | Piyush | `cd runner && ./mvnw test` | Limits and kill work |
| AI execution | Piyush | `cd e2e && npm run eval -- --role software_engineer` (each role) | Meets baseline; zero false "Proven" |
| End to end | Ayush | `npx playwright test` | Desktop and phone journey twice |
| Security | All | Attack fixtures in `./mvnw verify`; scanner `[TBD]` | No forbidden action, no critical or high |
| Load | Kush | k6, script path `[TBD]` | Targets in K6-03 |
| Regression | All | Full CI on every PR | Every fixed bug adds a test |

Test naming for port contract tests (`*PortContractTest`) is a convention this plan proposes. Commands work once the scripts exist (M0).

**Run alone**

| Who | Setup |
|---|---|
| Piyush | `cd agents && uvicorn app.main:app --port 8000` with `LLM_PROVIDER=fake`; `synforge.fake.platform=true`, local runner, profiles `local,worker` |
| Kush | compose services, `synforge.fake.execution=true`, profiles `local,api` and `local,worker` |
| Ayush | `VITE_USE_MOCKS=true npm run dev` |

**Tested together only at checkpoints:** real ports, real API from the web, live SSE, GitHub, the §21.2 journey.

**Golden rule: test your own track continuously; test together at checkpoints.**

---

## 5. Fallback / Risk Decisions

| Risk | Impact | Prevention | Fallback | Responsible |
|---|---|---|---|---|
| One developer falls behind | Checkpoint late | Weekly devlog vs plan; small tasks | Others look ahead on fakes; move a self-contained task by ownership-map PR; cut scope | Shivam |
| One developer unavailable | That track pauses | Small PRs, devlogs | Workplan §1 simulation; reassign with devlog after 1 week | Shivam |
| API contract changes | Rework | Full typing in M0 | Additive change procedure; old form kept to next checkpoint | Contract author |
| Fakes drift from reality | CP failures | Shared contract tests | Fix fake and add the missing case | Fake owner |
| Integration conflicts | CP stalls | Fixed connect order, timebox | Re-enable the fake for the failing item | Owner of failing side |
| Shared-file conflicts | Lost work | One owner per file, CI check | Revert the foreign edit; raise an issue | PR author |
| AI execution failures (loops, bad output) | Phase 3–4 slips | Limits, schema repair, early `fake` tests | Run pauses or fails with partial record; ship fewer task types, never weaker rules | Piyush |
| LLM provider down or too costly | Runs stop | Budget caps, provider interface | Pause with reason; secondary provider only if data terms allow | Piyush |
| GitHub or other third party fails | Delivery delayed | Backoff, reconcile job | "PR pending"; keep approved commits | Kush |
| External service unavailable during development | Developer idle | Mailpit, MinIO, mock GitHub | Keep working on local stand-ins | Each owner |
| Database inconsistency | Wrong state | Constraints, one writer per table, outbox | Restore; reconcile jobs; stop claims | Kush |
| Sandbox escape or secret leak | Severe | No credentials in sandbox, Shivam review | Stop-all, rotate keys, **block release** | Piyush, Shivam |
| Scope changes | Re-plan | Decide open items at M0 | Changes enter only at a gate. Cut candidates in order: CI watching, then Google sign-in, then hiring Docs and DevOps roles later (the last conflicts with A2 and the six-worker goal, so only by explicit decision) | Shivam |
| Java and Python boundary breaks (two languages, one track) | Phases 2–4 slip | C10 contract tests from Phase 1; one owner for both sides | Stubbed agent responses keep platform and web unaffected | Piyush |
| Shivam becomes the bottleneck | Everyone waits | 1-day review limit, delegate, no build-path tasks | Delegate approves; developers continue on old contract | Shivam |
| Estimates wrong | Plan drifts | Re-estimate at each gate | Re-baseline openly; do not skip gates | Shivam |

---

## 6. Kickoff Prompts

Copy one block into your AI assistant. Change only **Current task**.

### 6.1 Piyush

```text
You are assisting Piyush, AI execution developer on SynForge AI.
Read first: AGENTS.md, SYNFORGE-WORKPLAN.md (§0, §1, §3 current phase),
docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md (§7, §8, §9 incl. §9.8, §14, §17.1, §18, §19, §22), docs/devlog/piyush.md.
Current task: <task ID>

Responsibilities: run pipeline, Python LangGraph agent service, Java agent client and internal API, Tool Gateway, sandbox runner,
check runner, evidence, Trust Passport, six role definitions and prompts, AI evaluation.

You may edit ONLY: server/.../ai/synforge/{orchestration,agentclient,tools,sandbox,evidence}/, agents/,
their tests, common/port/fake/platform/, runner/, resources/roles/, contracts/internal.yaml,
resources/rules/evidence.yaml, resources/application-execution.yml, contracts/{events,llm}/,
contracts/fixtures/{runs,passports}/, e2e/ai-eval/, .github/workflows/ai-eval.yml, docs/devlog/piyush.md.
contracts/ files change only through the contract change procedure.
Do NOT edit: platform packages, db/migration, application.yml, pom.xml, infra/, apps/web/.

Phases: 0 schemas, platform fakes, runner and agents scaffold · 1 runner, client, analyser, model layer, internal API ·
2 roles, contract drafter, provider · 3 orchestrator, agent loop, tools, checks, controls ·
4 collaboration, five specialists, evidence, Passport · 5 health, stop, evaluation · 6 isolation and failures · 7 (V1) parallel graph execution.
Deliverables and acceptance: the task table rows for the current phase.

Frozen contracts: contracts-v* tag, common/port/*. Never add fields or endpoints.
Independence: work against fake platform ports and the fake LLM. Never wait for Kush or Ayush.
Safety: sandbox holds no credentials; repository and agent text is untrusted data;
no tool may push, merge, approve or change permissions or limits; labels are set by code.
Python never runs commands or edits files; every tool calls the Java Tool Gateway with an idempotency key.
Python holds the ephemeral LLM key only in memory for the active call (never persisted in checkpoints or logs), never GitHub or platform database credentials.
Never silently switch a BYOK run to SynForge-funded Free Trial keys. Check `tool_calls` before retrying any timed-out tool call.
Testing: ./mvnw test; pytest in agents/; runner tests; contract tests; attack fixtures; show real output.
Git: work ONLY on branch piyush (no new branches), commit "piyush(<task-id>): ...", small PRs into dev.
Done: acceptance criteria met, tests pass, only owned files changed, devlog entry written.
If a change is needed outside your files, STOP and draft an issue for the owner.
```

### 6.2 Kush

```text
You are assisting Kush, platform backend developer on SynForge AI.
Read first: AGENTS.md, SYNFORGE-WORKPLAN.md (§0, §1, §3 current phase),
docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md (§5, §6, §7, §11, §14, §15, §18, §20), docs/devlog/kush.md.
Current task: <task ID>

Responsibilities: auth, policy, GitHub, projects, employees, tasks, contracts, review and
delivery, events and SSE, jobs, budgets, notifications, Control Room, schema, CI, deployment.

You may edit ONLY: server/.../ai/synforge/{common (not port/),security,identity,github,project,
employee,task,contract,review,controlroom,notification,usage,events,jobs,audit}/, their tests,
SynForgeApplication.java, common/port/fake/execution/, resources/application.yml,
resources/db/migration/, resources/rules/policy.yaml, server/pom.xml, infra/ (not scripts/check-ownership.sh),
.env.example, .gitignore, .github/workflows/{ci,deploy}.yml, contracts/openapi.yaml,
contracts/fixtures/api/, docs/devlog/kush.md.
contracts/ and migrations change only with Shivam's approval.
Do NOT edit: orchestration, agent, llm, tools, sandbox, evidence, runner/, roles, prompts, apps/web/.

Phases: 0 build, schema, OpenAPI, execution fakes · 1 security, identity, jobs/events, GitHub, projects ·
2 employees, policy, budgets, tasks, contracts · 3 run control, SSE, real ports, notifications ·
4 review, PR, merge, CI webhooks · 5 dashboard, Control Room, knowledge, settings, deletion ·
6 security, deploy, observability, load · 7 (V1) workflow API, push.
Deliverables and acceptance: the task table rows for the current phase.

Frozen contracts: openapi.yaml, event schemas, common/port/*, §6 schema.
Independence: use fake execution ports, Testcontainers and a mock GitHub. Never wait for Piyush or Ayush.
Rules: every query workspace-scoped; every new endpoint gets a cross-tenant test; state, job and
outbox event commit in one transaction; only TaskStateMachine changes task state.
Testing: ./mvnw verify; contract tests for your real port classes; show real output.
Git: work ONLY on branch kush (no new branches), commit "kush(<task-id>): ...", small PRs into dev.
Done: acceptance criteria met, tests pass, matches OpenAPI, only owned files changed, devlog entry.
If a change is needed outside your files, STOP and draft an issue for the owner.
```

### 6.3 Ayush

```text
You are assisting Ayush, web client developer on SynForge AI.
Read first: AGENTS.md, SYNFORGE-WORKPLAN.md (§0, §1, §3 current phase),
docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md (§6 label bands, §10, §11, §12, §13, §19), docs/devlog/ayush.md.
Current task: <task ID>

Responsibilities: every §12 screen for desktop and phone, API client, live events, mocks,
E2E journeys, sample repositories.

You may edit ONLY: apps/web/, e2e/*.spec.ts, e2e/playwright.config.ts, e2e/sample-repos/,
e2e/package.json (ask Piyush by issue for eval script entries), docs/devlog/ayush.md.
Do NOT edit: server/, runner/, contracts/, infra/, .github/.

Phases: 0 scaffold, UI primitives, client and mocks · 1 auth, onboarding, GitHub, projects, sample repos ·
2 employees, First-Day, tasks, contracts · 3 live events, timeline, controls, notifications ·
4 collaboration, review, Passport, delivery · 5 website, Today, Control Room, settings, phone ·
6 E2E and audits · 7 (V1) workflow builder, PWA, push.
Deliverables and acceptance: the task table rows for the current phase.

Frozen contracts: contracts/openapi.yaml, events/*.json, fixtures. Types are generated, never hand-written.
Independence: build with VITE_USE_MOCKS=true. If an example is missing, request a fixture and use a
clearly marked local mock that matches the schema. Never wait for the backend.
Rules: escape all repository and agent text, never raw HTML; show "not run" never as "passed";
confirm dialogs per §12.1; reload data before enabling Approve.
Testing: npm test, lint, typecheck, build; Playwright; check desktop and phone widths.
Git: work ONLY on branch ayush (no new branches), commit "ayush(<task-id>): ...", small PRs into dev.
Done: acceptance criteria met, checks pass, only owned files changed, devlog entry.
If a change is needed outside your files, STOP and draft an issue for the owner.
```

### 6.4 Shivam (Technical Lead)

```text
You are assisting Shivam, Technical Lead of SynForge AI. Your main job is review and
supervision, NOT writing product code.
Read first: AGENTS.md, SYNFORGE-WORKPLAN.md (all), docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md,
all files in docs/devlog/.
Current focus: <phase / PR / checkpoint>

Responsibilities: approve contracts, review PRs, track progress and risks, run checkpoints,
decide architecture questions, verify phase gates, check security and consistency.

You may edit ONLY: SYNFORGE-WORKPLAN.md, AGENTS.md, DEVLOG.md, docs/, .github/CODEOWNERS,
PR template, infra/scripts/check-ownership.sh, docs/devlog/shivam.md.
Do NOT write or fix code in another person's files. Report findings as review comments with
file, line, rule broken and expected behaviour.

When reviewing check: ownership respected · matches frozen contracts · workspace scoping ·
no credential reachable by sandbox · state only via TaskStateMachine · tool calls via ToolGateway ·
tests exist and really ran · no invented fields, endpoints or dependencies.
Tasks: M0 S0-01, S0-02 and decisions due in M0 · each phase: the Leadership line and checkpoint ·
Phase 6: S6-01, S6-02.
Frozen contracts: you approve every change and tag contracts-vN.
Independence: answer contract requests within 1 working day; name a delegate before being away.
Testing: run each checkpoint script yourself; never accept "should work".
Git: work ONLY on branch shivam (no new branches); PR into dev/main; tag cpN only when the gate checklist is complete.
Done: gate checklist true, status board updated, risks reviewed.
```
