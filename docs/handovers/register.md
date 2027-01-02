# Task Handover Register

Tracks temporary task transfers per `SYNFORGE-TEMPORARY-TASK-HANDOVER-PROTOCOL.md` (Template E). Normal ownership in `SYNFORGE-WORKPLAN FINAL.md` §0 does not change.

| ID | Task | Owner | Temporary owner | Paths and tables | Start | Closed | Status |
|---|---|---|---|---|---|---|---|
| H-001 | K1-01–K1-05 (whole Phase 1) | Kush | Krishna (`krishna`) | `server/src/main/java/ai/synforge/{common,security,identity,jobs,events,audit,github,project}/**` (except `common/port/**`), matching `server/src/test/java/ai/synforge/**`, `.env.example`, `infra/docker-compose.yml` *(tables: `sessions`, `idempotency_keys`, `internal_idempotency_keys`, `audit_logs`, `users`, `auth_identities`, `email_codes`, `workspaces`, `memberships`, `onboarding_profiles`, `jobs`, `outbox_events`, `activity_events`, `task_runs.last_seq`, `github_connections`, `repositories`, `webhook_deliveries`, `projects`, `project_analyses`, `knowledge_entries`)* | 2027-01-02 | — | Active |
