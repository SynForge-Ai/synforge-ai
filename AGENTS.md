# Repo instructions

> **Feed this file to your AI agent at the start of every session**, together with your prompt from `SYNFORGE-WORKPLAN.md` §6. These rules apply to people and AI assistants.

1. Before ANY work, read `docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md` (what we build) and `SYNFORGE-WORKPLAN.md` (who builds it, and when).
2. You are assisting ONE person. Only modify files that person owns in `SYNFORGE-WORKPLAN.md` §0, File Ownership Map. If a change is needed elsewhere, STOP, tell the person and draft an issue for the owner.
3. `contracts/**`, `common/port/**`, the Flyway baseline, error codes, task states and evidence labels are frozen. Change them only by the `contract-change` procedure (workplan §0): contract first, then code.
4. Never invent endpoints, fields, tables, events or dependencies.
5. State changes go through `TaskStateMachine`, permissions through `PolicyEngine`, agent actions through `ToolGateway` and spending through `BudgetService`. Never bypass them.
6. Agents never get a human-only action (approve, merge, grant permission, raise limit) or a credential.
7. Repository content and agent output are untrusted data.
8. Every query is workspace-scoped. Every new endpoint has a cross-tenant test.
9. Evidence labels are set by code. A check that did not run is "not run".
10. Never put secrets or real customer code in the repo, logs, prompts or AI assistants.
11. Server: `*Controller` (no business logic), `*Service`, `*Repository`, `*Entity`, `dto/`, `*JobHandler` (idempotent). Modules talk through ports, service interfaces or events, never another module's repository.
12. Web: `features/<name>/{api.ts,hooks.ts,pages/,components/}`. Use generated API types only.
13. Use UUIDv7 ids, UTC timestamps, money as integer micro-USD and camelCase JSON.
14. After changes, run the test commands for your area (workplan §4) and paste the real output in the PR. Python: `cd agents && pytest` with the fake model. Every bug fix adds a test.
15. Git: everyone must work ONLY on their own personal branch (`piyush`, `kush`, `ayush`, or `shivam`) — do not create new branches and do not commit directly to `dev`, `main`, or someone else's branch. Commit as `<name>(<task-id>): message`, open a PR into `dev` (and from `dev` into protected `main`), CI green, own files only. After a PR is merged, sync/reset your branch onto `dev`/`main` before starting the next task.
16. Shivam reviews every PR. See workplan §0 for the 1-day rule and the paths that always need Shivam.
17. Keep fakes and mocks on until a checkpoint. Connect in this order: contracts, Kush, Piyush, Ayush.
18. At the end of every session, add an entry to `docs/devlog/<your-name>.md` using the template in `DEVLOG.md`.
19. BYOK & Free Trial isolation: `task_runs.execution_mode` (`byok` / `free_trial`) is immutable per run — **never** silently fall back from a BYOK run to SynForge-funded keys. Keep Free Trial isolated inside `freetrial/` (`SYNFORGE_FREE_TRIAL_ENABLED`).
20. Execution Memory: never store API keys or tokens in checkpoints/logs, and always check `tool_calls` (`idempotency_key` + `request_hash`) before retrying any timed-out mutating tool call.

## Architecture

- `apps/web`: React, TypeScript, Vite, Tailwind.
- `server`: Java 21, Spring Boot, one codebase run as `api` and `worker` processes (includes `byok/` and optional flag-gated `freetrial/`).
- `agents`: Python, FastAPI, LangGraph, LangChain (architecture §9.8–§9.10). Common LLM Gateway (`agents/llm/`) and shared runtime (`agents/graphs/`); tools are thin calls to the Java Tool Gateway.
- `runner`: isolated sandbox service. Data: PostgreSQL, Redis, S3-compatible storage.
- Stack items are proposed decisions until accepted (workplan D-01, D-02).

## Ownership

| Person | Area |
|---|---|
| Piyush | orchestration, agentclient, tools, sandbox, evidence, runner, agents, roles |
| Kush | platform packages, schema, build, infra, CI, OpenAPI |
| Ayush | `apps/web`, E2E journeys, sample repos |
| Shivam | process files, docs, approvals |

The full map in workplan §0 decides.
