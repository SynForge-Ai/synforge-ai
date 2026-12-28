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
