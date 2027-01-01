## 2027-01-01
- **Phase / task:** Phase 1 / P1-02 `RunnerClient`
- **Status:** READY FOR INTEGRATION (depends on `contracts/runner.yaml`, PR 38)
- **Files changed:** `server/src/main/java/ai/synforge/sandbox/{RunnerClient,RunnerException}.java`; `server/src/test/java/ai/synforge/sandbox/{RunnerClientTest,RunnerClientIT}.java`; `docs/devlog/piyush.md`
- **Work completed:** The server can create a sandbox, upload a project, run commands, get the patch and destroy the sandbox. Sandboxes are destroyed when the work fails or the run is cancelled, also if the runner answers only after the caller has given up. Destroying is tried three times; nothing else is retried, because a command may already have run.
- **Tests performed:** `cd server && ./mvnw test`: 238 run, 0 failures (20 new, with a stub runner). `RunnerClientIT`: 3 run, 0 failures, with the real runner and Docker. Messages are checked against `contracts/runner.yaml`.
- **Issues:** If the server crashes, its sandboxes stay until their maximum lifetime (2 hours) and count towards the limit of 4. Crash recovery is P3-05 and P3-06. Output is not redacted here; the caller must do that. `RunnerClientIT` builds the runner first, so the server CI job takes longer.
- **Next steps:** P1-03 `ProjectAnalyzer`. Dependency downloads still need the registry proxy (Kush).
- **Hours spent / remaining estimate:** 0.1 / 0 (estimated from commit times)

## 2027-01-01
- **Phase / task:** Phase 1 / P1-01 runner API; P1-05 review follow-up; contract changes from the PR 37 review
- **Status:** IN REVIEW (needs Shivam; label `contract-change`)
- **Files changed:** `contracts/runner.yaml`; `runner/{pom.xml,API-PROPOSAL.md}`; `runner/src/**`; `common/port/BudgetService.java`, its fake and contract test; `server/.../agentclient/{AgentTokens,InternalSecurityConfig,InternalService,InternalController}.java` and two tests; `docs/devlog/piyush.md`
- **Work completed:** The runner API is built and checked against the new `contracts/runner.yaml`. Archives over 256 MB are refused, at most 4 sandboxes run at once on a machine, and outside `local` and `ci` the runner starts only on a loopback address. `BudgetService.settle` and `release` take the scope: a reservation of another run or workspace gives `NOT_FOUND`. Secrets padded with spaces are refused.
- **Tests performed:** `cd server && ./mvnw test`: 218 run, 0 failures. Runner, as separate Maven goals: 22 unit tests and 30 with real containers, 0 failures. Packaged runner over HTTP: upload, command, diff and destroy work on the Java and Python images too; a fifth sandbox gets 503; `0.0.0.0` without profile `local` stops startup.
- **Issues:**
  1. **Shivam:** approve `contracts/runner.yaml`, the 256 MB archive limit, the limit of 4 sandboxes (4 GB each, so 16 GB) and the error body `{message}`.
  2. **Shivam:** the budget scope compares workspace and run, not the employee, because a settle request names none. Drafts of one workspace have no run, so they are not separated from each other. The port table in Workplan section 0 needs the new signatures.
  3. **Kush:** `BudgetService` must pass the extended contract test (K2-03). Still open: the registry proxy, and the two `AGENT_*` secrets in `.env.example` and compose.
  4. Not done: `ContractDrafter.DraftRequest` and `/internal/llm/complete`. They belong in one contract change before P2-02.
- **Next steps:** P1-02 `RunnerClient`.
- **Hours spent / remaining estimate:** 0.3 / 0 (estimated from commit times)

## 2026-12-31
- **Phase / task:** Phase 1 / P1-01 runner: upload and diff
- **Status:** IN PROGRESS (the HTTP endpoints wait for Shivam's approval of `runner/API-PROPOSAL.md`)
- **Files changed:** `runner/API-PROPOSAL.md`; `runner/src/main/java/ai/synforge/runner/{ExecService,DiffException,SandboxLimits}.java`; `runner/src/main/resources/application.yml`; `runner/src/test/java/ai/synforge/runner/{SandboxFilesIT,ExecServiceIT,SandboxLimitsTest}.java`; `docs/devlog/piyush.md`
- **Work completed:** The runner can unpack a project archive in a sandbox and return all changes since then as a git patch. The archive is unpacked inside the sandbox, so a hostile one cannot reach the runner. The patch keeps exact bytes, including binary files and line endings. It is never cut: a patch over 10 MB is refused.
- **Tests performed:** Unit tests, `ExecServiceIT` and `SandboxFilesIT` in `runner/`, run as separate Maven goals: 39 run, 0 failures (14 unit tests, 25 with real containers on Docker 29.2.1 and `runc`). Covers damaged, oversized and path-escaping archives, and applying a patch to fresh files gives identical files. Only the Node.js image was tested with upload and diff.
- **Issues:** Still open from 2026-12-30: approval of the runner API, and the registry proxy (Kush). New values to approve: 10 MB per diff, 2 minutes per upload or diff, error `422`. New files that `.gitignore` names are not in the patch.
- **Next steps:** After approval: `SandboxController`, then P1-02 `RunnerClient`.
- **Hours spent / remaining estimate:** 0.6 / 0.3 (estimated from commit times)

## 2026-12-30
- **Phase / task:** Phase 1 / P1-05 Java and Python connection
- **Status:** IN REVIEW (security change and one port gap need Shivam, see Issues)
- **Files changed:** `server/src/main/java/ai/synforge/agentclient/**` and its tests; `agents/app/{tokens,errors,platform,main}.py`; `agents/tests/{test_tokens,test_platform}.py`; `agents/.env.example`; `docs/devlog/piyush.md`
- **Work completed:** Java can call all four routes of the agent service. Python can call `/internal/budget/reserve`, `/internal/budget/settle` and `/internal/events`, each with a token and an idempotency key. Tokens are tied to one run, draft or briefing and expire. Python can check a token but cannot create one, and cannot see the workspace, job or fence. Agent text is redacted before it is stored.
- **Tests performed:** `cd server && ./mvnw package`: 217 run, 0 failures. `cd agents && pytest -q`: 136 passed. Messages of both sides are checked against `contracts/internal.yaml`, and one fixed token is checked in both languages. Started the server with PostgreSQL: a bad token from the Python client gets 401.
- **Issues:**
  1. **Shivam (security, contract change):** `BudgetService.settle` takes only a reservation ID, so a run could settle the reservation of another run or workspace if it knew the ID. It needs the scope as well.
  2. **Shivam (contract change):** `ContractDrafter.DraftRequest` has no workspace ID and no model settings, but C10 needs both. Needed for P2-02.
  3. **Shivam (review):** `/internal/**` has its own security chain in `agentclient/InternalSecurityConfig`, and the token format is proposed.
  4. **Kush:** add `AGENT_TOKEN_SECRET` (server only) and `AGENT_SHARED_SECRET` (server and agents) to `.env.example` and compose. At least 32 characters and different. Outside profiles `local` and `ci` the server does not start without them. nginx must not expose `/internal`.
  5. Not built: `/internal/tools` (P3-03), checkpoints and failover (P3-07). The events `handoff.created`, `finding.raised` and `graph.stopped` get 409 until something handles them. Real models have no price yet, so they are refused (D-06).
- **Next steps:** Shivam reviews. Then P1-02 once the runner API is approved.
- **Hours spent / remaining estimate:** 0.2 / 0 (estimated from commit times)

## 2026-12-30
- **Phase / task:** Phase 1 / P1-04 model layer
- **Status:** READY FOR INTEGRATION
- **Files changed:** `agents/llm/{__init__,config,errors,fake,gateway}.py`; `agents/tests/test_llm_gateway.py`; `agents/requirements.txt`; `docs/devlog/piyush.md`
- **Work completed:** One gateway for all model calls: timeout, limited retries with backoff, checked answers and tool calls, and exactly one repair of an unusable answer. Answers that were cut off never run a tool. Provider errors become one set of categories and never contain the key or the provider's message. A fake model plays back recorded replies.
- **Tests performed:** `cd agents && pytest -q`: 136 passed (38 for the gateway).
- **Issues:** Only the fake model works. Budget calls and redaction before sending follow in P2-03, real providers in P2-04. Reference 8.1 says 3 retries, section 5 says `LLM_MAX_RETRIES=2`; section 5 is used.
- **Next steps:** P2-02 and P2-03 build on it.
- **Hours spent / remaining estimate:** 0.1 / 0 (estimated from commit times)

## 2026-12-30
- **Phase / task:** Phase 1 / P1-01 runner: command execution and limits
- **Status:** IN PROGRESS (API and registry proxy need answers, see Issues)
- **Files changed:** `runner/pom.xml`; `runner/API-PROPOSAL.md`; `runner/src/main/java/ai/synforge/runner/{ExecService,OutputLimiter,SandboxLimits,SandboxException}.java`; `runner/src/main/resources/application.yml`; `runner/src/test/java/ai/synforge/runner/{ExecServiceIT,OutputLimiterTest,SandboxLimitsTest}.java`; `runner/src/test/resources/junit-platform.properties`; `docs/devlog/piyush.md`
- **Work completed:** The runner can create a sandbox, run a command in it and destroy it. Sandboxes are non-root and read-only, have no capabilities or network, and have CPU, memory, process and disk limits. After every command all its processes are killed; if that cannot be confirmed, the sandbox is destroyed. Output is capped, keeping the start and the end. A sandbox removes itself after its maximum lifetime, even if the runner has crashed.
- **Tests performed:** `cd runner && ./mvnw verify`: 29 run, 0 failures (14 unit tests, 15 with real containers on Docker 29.2.1 and `runc`). Covers timeout, background processes, fork bomb, full disk, memory, blocked network and metadata address, and no runner environment in the sandbox.
- **Issues:** No contract defines the runner API or the limit values, so both are proposed in `runner/API-PROPOSAL.md` for Shivam. Kush: which registry proxy will `infra/` provide? Without it, dependency downloads fail. Not tested on gVisor (P6-01). `SandboxController`, upload and diff are not built.
- **Next steps:** Shivam reviews the proposal; then build the controller, upload and diff. Meanwhile P1-04 or P1-05.
- **Hours spent / remaining estimate:** 0.2 / 0.9 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-04 follow-up: C10 additions for BYOK and Execution Memory (Reference 9.9, 9.10)
- **Status:** IN REVIEW (needs Shivam's approval; label `contract-change`)
- **Files changed:** `contracts/internal.yaml`; `agents/tests/test_internal_contract.py`; `docs/devlog/piyush.md`
- **Work completed:** Added `POST /internal/checkpoints`, `GET /internal/checkpoints/latest` and `POST /internal/llm/failover`. Draft, briefing, start and resume requests now carry `llm` settings (provider, model and key per purpose). Contract only; no runtime code, because Phase 1 waits for `contracts-v1`.
- **Tests performed:** `cd agents && pytest -q`: 66 passed. `openapi-spec-validator contracts/internal.yaml`: OK.
- **Issues:** Three differences from the Reference for Shivam to confirm. (1) Java takes the job and fence from the run token, because Python never receives them. (2) Java sets commits, changed files, check results and `verified`, so an agent cannot claim them. (3) Java must not store the API key in `internal_idempotency_keys` when it replays a failover response. Also open: drafts and briefings have no run, so they cannot use failover and report a bad key only as `LLM_UNAVAILABLE`.
- **Next steps:** Shivam reviews. Kush needs the same rules for the `run_checkpoints` table and the BYOK module. Then P1-01 once `contracts-v1` is tagged.
- **Hours spent / remaining estimate:** 0.3 / 0 (rough estimate)

## 2026-12-28
- **Phase / task:** M0 / P0-04 follow-up: container image for the agent service (needed by K0-05)
- **Status:** READY FOR INTEGRATION
- **Files changed:** `agents/Dockerfile`; `agents/.dockerignore`; `docs/devlog/piyush.md`
- **Work completed:** Added the agent service image: Python 3.12 pinned by digest, non-root user, port 8000, port-based health check. Secret files, tests and local files are kept out of the image.
- **Tests performed:** `docker build agents`: OK. Container run with a read-only root file system and no capabilities: healthy, `/openapi.json` returns 200, stops cleanly. Planted `.env`, `.key` and `.pem` files, also in subfolders: not in the image. `cd agents && pytest -q`: 58 passed.
- **Issues:** `contracts/internal.yaml` has no health endpoint for this service, so the health check only tests that the port is open. `requirements.txt` has version ranges and includes `pytest`, so builds are not fully repeatable and the image contains the test tools.
- **Next steps:** Kush adds the `agents` service to `infra/docker-compose.yml` (K0-05). Then P1-01 once `contracts-v1` is tagged.
- **Hours spent / remaining estimate:** 0.3 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-02 follow-up from the PR 15 review (command check, internal idempotency)
- **Status:** IN REVIEW (added to PR 20; needs Shivam's approval)
- **Files changed:** `common/port/{PolicyEngine,InternalIdempotency,PortException}.java`; `fake/platform/{FakePolicyEngine,FakeInternalIdempotency,FakePlatformConfig}.java`; port contract tests; `docs/devlog/piyush.md`
- **Work completed:** `PolicyEngine.Resource` has a nullable `command`. `run_command` must equal an entry of the grant's `allowedCommands`, if it has any. Added the `InternalIdempotency` port with its fake and contract test, so `/internal/*` handlers never touch Kush's `internal_idempotency_keys` table.
- **Tests performed:** `cd server && ./mvnw test`: 130 run, 0 failures.
- **Issues:** Shivam to confirm that a command outside `allowedCommands` is denied, with the proposed rule ID `POL_COMMAND_NOT_ALLOWED`. `openapi.yaml` also has the grant constraints `allowPaths` and `denyPaths`, but no policy rule covers them, and the fake ignores them.
- **Next steps:** Shivam reviews PR 20; Kush builds the real port. Then P1-01 once `contracts-v1` is tagged.
- **Hours spent / remaining estimate:** 0.2 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-01 and P0-02 changes from Shivam's C6 review (C6-03, C6-04)
- **Status:** IN REVIEW (needs Shivam's approval; label `contract-change`)
- **Files changed:** `contracts/llm/contract-draft.schema.json`; `contracts/fixtures/runs/contract-draft.sample.json`; `agents/tests/test_contract_schemas.py`; `common/port/{ActivityLog,TaskTransitions,RunContextReader,StaleJobException}.java`; four fakes and `FakePlatformConfig.java`; port contract tests; `docs/devlog/piyush.md`
- **Work completed:** C6-04: `ActivityLog.append` and a worker overload of `TaskTransitions.transition` take `(jobId, fence)` and throw `StaleJobException` when the job is no longer held. C6-03: contract drafts have a required `excludedPaths` list of path globs beside the readable `exclusions`; the policy uses only the globs. `POL_DEFAULT_DENY` (C6-02) is now covered by the policy contract test.
- **Tests performed:** `cd server && ./mvnw test`: 113 run, 0 failures. `cd agents && pytest -q`: 58 passed. `openapi-spec-validator` on `contracts/internal.yaml` and `contracts/openapi.yaml`: OK.
- **Issues:** The name `excludedPaths` is proposed. Kush needs to store it, include it in `content_hash` and add it to `contracts/openapi.yaml`, so the user sees what is enforced. An exclusion without a path glob is not enforced by code.
- **Next steps:** Shivam reviews; then P1-01 once `contracts-v1` is tagged.
- **Hours spent / remaining estimate:** 0.2 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-03 runner scaffold and sandbox images
- **Status:** IN REVIEW (`runner/` needs Shivam's review)
- **Files changed:** `runner/{pom.xml,mvnw,mvnw.cmd,.mvn/wrapper/maven-wrapper.properties,.gitattributes}`; `runner/src/main/java/ai/synforge/runner/{RunnerApplication,SandboxRuntime}.java`; `runner/src/main/resources/application.yml`; two test classes; `runner/images/{node,java,python}/Dockerfile`; `runner/images/test.sh`; `docs/devlog/piyush.md`
- **Work completed:** Added the runner service with `GET /health` on port 8090. Startup fails without `runsc`, except with profile `local`. Added the three D-05 base images (Node.js 22, Java 21 with Maven, Python 3.12), pinned by digest, non-root, and usable with a read-only root file system.
- **Tests performed:** `cd runner && ./mvnw verify`: 7 run, 0 failures. `./mvnw spring-boot:run`: `/health` returns UP. `runner/images/test.sh`: node, java and python OK without network, capabilities or a writable root.
- **Issues:** The Reference gives no health path or image versions, so both are proposed. The runner listens on 127.0.0.1 only until callers are authenticated (D-15). P1-01 must mount `/tmp` with exec, because Maven loads native libraries from it.
- **Next steps:** Shivam reviews; Kush adds the `runner` CI job (K0-05). Then Phase 1 once `contracts-v1` is tagged.
- **Hours spent / remaining estimate:** 0.5 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-02 platform ports, fakes and contract tests
- **Status:** IN REVIEW (C6 and C7 proposed, needs Shivam's approval)
- **Files changed:** `common/port/*.java` (22 files), `common/port/fake/platform/*.java` (14 files), and their tests in `server/src/test/java/ai/synforge/common/port/`; `docs/devlog/piyush.md`
- **Work completed:** Added the 13 platform ports of Workplan section 0 with `JobHandler`, shared types and the payloads of `task_run`, `checks_run` and `passport_build`. Added an in-memory fake and an abstract contract test for each port. `synforge.fake.platform=true` switches the fakes on; startup fails unless profile `local` or `ci` is active.
- **Tests performed:** `cd server && ./mvnw test` (Java 21): 102 run, 0 failures. `FlywayBaselineIT` not run (needs Docker).
- **Issues:** Not in the port table, needed by C10: `ApprovalRequests.status` and `TaskMessages.answer`. Policy has no rule ID for "no matching allow means deny" (proposed `POL_DEFAULT_DENY`). Contract exclusions can be prose, but the policy matches paths (the fake reads them as globs). No owner is listed for `internal_idempotency_keys`. `ActivityLog` and `TaskTransitions` take no `fence`, as in the port table. `TaskState` is part of C8 (Kush).
- **Next steps:** Shivam reviews; Kush adds the platform job payloads and extends the contract tests; then P0-03.
- **Hours spent / remaining estimate:** 0.5 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-01 contract schemas (gaps closed before the freeze)
- **Status:** IN REVIEW (needs Shivam's approval)
- **Files changed:** `contracts/events/activity.schema.json`; `contracts/llm/{passport,role-definition,final-report,handoff}.schema.json`; `contracts/fixtures/runs/{passport,role-definition,activity-events}.sample.json`; `agents/tests/test_contract_schemas.py`; `docs/devlog/piyush.md`
- **Work completed:** Typed the payload of all 16 activity events and added a sample of each. Added the missing Reference 19.E contents to the Trust Passport. Added `demoTask` to role definitions. Made `testName` optional in the final report. Limited hand-off finding severity to the five database values and added optional `notes`.
- **Tests performed:** `cd agents && pytest -q`: 47 passed; `openapi-spec-validator` on `contracts/internal.yaml` and `contracts/openapi.yaml`: OK.
- **Issues:** Field names the Reference does not give are proposed. The new Passport fields are required, so Kush's `contracts/fixtures/api/passport.json` no longer matches the schema and needs updating.
- **Next steps:** Shivam reviews; Kush updates the Passport sample; then P0-02.
- **Hours spent / remaining estimate:** 1.0 / 0 (estimated from commit times)

## 2026-12-28
- **Phase / task:** M0 / P0-04 agent service scaffold
- **Status:** IN REVIEW (C10 proposed, needs Shivam's approval)
- **Files changed:** `agents/.env.example`, `agents/requirements.txt`, `agents/app/__init__.py`, `agents/app/main.py`, `agents/tests/test_main.py`, `agents/tests/test_internal_contract.py`, `agents/pytest.ini`, `contracts/internal.yaml`, `docs/devlog/piyush.md`
- **Work completed:** Restored the FastAPI scaffold (started 2026-12-27) from a local stash onto a branch brought up to date with `dev`. It has the ASGI entrypoint, environment template, Python dependencies and a startup smoke test. Drafted `contracts/internal.yaml` with all eight C10 routes fully typed, plus tests for it (adds `pyyaml` and `jsonschema` to `requirements.txt`). Added `pytest.ini` to fix imports in CI. Idempotency keys sent during a run must now start with the run ID.
- **Tests performed:** `cd agents && python -m pytest -q`: 13 passed; `openapi-spec-validator` on `contracts/internal.yaml`: OK.
- **Issues:** Fields the Reference does not settle are marked "Proposed" in the contract. `idempotency_keys.user_id` is NOT NULL, so that table cannot store keys for internal calls that have no user. Kush will add `internal_idempotency_keys` (PR #8). Still open: `tool_calls` has no `request_hash` or stored response, so a changed or repeated tool request cannot be fully checked or replayed.
- **Next steps:** Shivam reviews C10; then close the P0-01 schema gaps and start P0-02.
- **Hours spent / remaining estimate:** 0.5 / 7.5

## 2026-12-27
- **Phase / task:** M0 / P0-01 contract schemas
- **Status:** READY FOR INTEGRATION
- **Files changed:** `contracts/events/activity.schema.json`; `contracts/llm/{contract-draft,final-report,handoff,role-definition,passport}.schema.json`; six samples in `contracts/fixtures/runs/`; `docs/devlog/piyush.md`
- **Work completed:** Added JSON Schemas for the documented SSE activity envelope, contract draft, final report, role definition, collaboration hand-off and Trust Passport, plus matching sample documents.
- **Tests performed:** Python `jsonschema` Draft 2020-12 schema checks and all six fixture validations passed; negative check confirmed a `not_verified` Passport item without a reason is rejected; `git diff --check` passed.
- **Issues:** The Reference does not specify payload fields for each event type or the full serialized shape of every Passport content section; those areas remain limited to the documented envelope and examples for Shivam's contract review.
- **Next steps:** Request Shivam's review before treating these initial contracts as frozen; continue P0-02/P0-04 only against the approved port/API contracts.
- **Hours spent / remaining estimate:** 0.5 / 10.5

## 2026-12-27
- **Phase / task:** M0 / Project health check
- **Status:** BLOCKED
- **Files changed:** docs/devlog/piyush.md
- **Work completed:** Reviewed repository structure, ownership rules, architecture/workplan, Git state, CI, web manifest, backend layout, and test entry points.
- **Tests performed:** `pytest` in agents: collected 0 tests and exited 5; `npm run lint && npm run typecheck && npm run build` in apps/web: lint and dependencies missing, build blocked by missing tsconfig.json; `mvn test` in server: Maven unavailable.
- **Issues:** Project is at a Phase 0 scaffold state. 118 files are zero-byte placeholders, including the Java Maven pom, web source entry points, contracts, and infra files. Java is 1.8 rather than the required Java 21, Maven is unavailable, and web dependencies/configuration are not present.
- **Next steps:** Restore Piyush-owned runtime scaffolds and test entry points after Kush restores the build, contract, and infrastructure foundation.
- **Hours spent / remaining estimate:** 0.5 / TBD
