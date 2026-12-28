-- SynForge AI baseline schema (Architecture sections 6.5 and 6.6 + Workplan D-10):
-- approvals, trust passports, delivery, operations, and immutability triggers.

CREATE TABLE approvals (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  task_id uuid NOT NULL REFERENCES tasks,
  kind text NOT NULL CHECK (kind IN ('contract', 'result', 'permission', 'budget', 'merge', 'workflow_gate')),
  subject jsonb NOT NULL,
  status text NOT NULL CHECK (status IN ('pending', 'approved', 'rejected', 'changes_requested', 'expired')),
  decided_by uuid REFERENCES users,
  decided_at timestamptz,
  comment text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (status IN ('pending', 'expired') OR (decided_by IS NOT NULL AND decided_at IS NOT NULL))
);
CREATE INDEX approvals_pending ON approvals (workspace_id, created_at) WHERE status = 'pending';

CREATE TABLE review_comments (
  id uuid PRIMARY KEY,
  approval_id uuid NOT NULL REFERENCES approvals ON DELETE CASCADE,
  author_id uuid NOT NULL REFERENCES users,
  file_path text,
  line int,
  body text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE pull_requests (
  id uuid PRIMARY KEY,
  task_id uuid NOT NULL REFERENCES tasks,
  run_id uuid NOT NULL REFERENCES task_runs,
  github_number int NOT NULL,
  url text NOT NULL,
  head_sha text NOT NULL,
  status text NOT NULL CHECK (status IN ('open', 'merged', 'closed')),
  merged_by_user_id uuid REFERENCES users,
  merged_at timestamptz,
  UNIQUE (task_id, github_number)
);

CREATE TABLE trust_passports (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  task_id uuid NOT NULL REFERENCES tasks,
  run_id uuid NOT NULL REFERENCES task_runs,
  version int NOT NULL,
  status text NOT NULL CHECK (status IN ('issued', 'sealed', 'superseded')),
  document_artifact_id uuid NOT NULL REFERENCES artifacts,
  content_hash text NOT NULL,
  previous_hash text,
  signature text NOT NULL,
  key_id text NOT NULL,
  decision_approval_id uuid REFERENCES approvals,
  issued_at timestamptz NOT NULL DEFAULT now(),
  sealed_at timestamptz,
  UNIQUE (task_id, version)
);

CREATE TABLE passport_items (
  id uuid PRIMARY KEY,
  passport_id uuid NOT NULL REFERENCES trust_passports ON DELETE CASCADE,
  criterion_id uuid REFERENCES contract_criteria,
  statement text NOT NULL,
  label text NOT NULL CHECK (label IN ('proven', 'checked', 'not_verified')),
  reason text,
  needs_attention boolean NOT NULL DEFAULT false,
  CHECK (label <> 'not_verified' OR reason IS NOT NULL)
);

CREATE TABLE evidence_links (
  item_id uuid NOT NULL REFERENCES passport_items ON DELETE CASCADE,
  artifact_id uuid NOT NULL REFERENCES artifacts,
  check_result_id uuid REFERENCES check_results,
  PRIMARY KEY (item_id, artifact_id)
);

CREATE TABLE notifications (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  user_id uuid NOT NULL REFERENCES users,
  type text NOT NULL,
  title text NOT NULL,
  link text NOT NULL,
  dedupe_key text NOT NULL,
  read_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, dedupe_key)
);
CREATE INDEX notifications_unread ON notifications (user_id, created_at DESC) WHERE read_at IS NULL;

CREATE TABLE notification_preferences (
  user_id uuid NOT NULL REFERENCES users ON DELETE CASCADE,
  type text NOT NULL,
  channel text NOT NULL CHECK (channel IN ('in_app', 'push', 'email')),
  enabled boolean NOT NULL,
  PRIMARY KEY (user_id, type, channel)
);

CREATE TABLE push_subscriptions (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users ON DELETE CASCADE,
  endpoint text NOT NULL UNIQUE,
  p256dh text NOT NULL,
  auth text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE usage_records (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  employee_id uuid REFERENCES ai_employees,
  run_id uuid REFERENCES task_runs,
  provider_request_id text,
  model text,
  input_tokens bigint NOT NULL DEFAULT 0,
  output_tokens bigint NOT NULL DEFAULT 0,
  sandbox_seconds int NOT NULL DEFAULT 0,
  cost_micro bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider_request_id)
);
CREATE INDEX usage_by_employee ON usage_records (employee_id, created_at);

CREATE TABLE spending_limits (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  employee_id uuid REFERENCES ai_employees,
  period text NOT NULL CHECK (period IN ('month', 'total')),
  period_start date NOT NULL,
  limit_micro bigint NOT NULL CHECK (limit_micro >= 0),
  spent_micro bigint NOT NULL DEFAULT 0,
  reserved_micro bigint NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX limit_per_scope ON spending_limits (
  workspace_id,
  coalesce(employee_id, '00000000-0000-0000-0000-000000000000'::uuid),
  period,
  period_start
);

CREATE TABLE jobs (
  id uuid PRIMARY KEY,
  -- D-10: nullable so non-workspace jobs (e.g. cleanup, unresolved webhooks) remain supported
  -- while workspace stop-all blocks claims for stopped workspaces.
  workspace_id uuid REFERENCES workspaces,
  type text NOT NULL,
  payload jsonb NOT NULL,
  status text NOT NULL CHECK (status IN ('queued', 'running', 'done', 'failed', 'dead')),
  priority int NOT NULL DEFAULT 0,
  run_after timestamptz NOT NULL DEFAULT now(),
  attempts int NOT NULL DEFAULT 0,
  max_attempts int NOT NULL,
  fence bigint NOT NULL DEFAULT 0,
  locked_by text,
  lease_expires_at timestamptz,
  dedupe_key text,
  last_error text
);
CREATE INDEX jobs_ready ON jobs (priority DESC, run_after) WHERE status = 'queued';
CREATE INDEX jobs_workspace ON jobs (workspace_id, status) WHERE workspace_id IS NOT NULL;
CREATE UNIQUE INDEX jobs_dedupe ON jobs (dedupe_key) WHERE status IN ('queued', 'running');

CREATE TABLE outbox_events (
  id bigserial PRIMARY KEY,
  workspace_id uuid NOT NULL,
  type text NOT NULL,
  payload jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  published_at timestamptz
);
CREATE INDEX outbox_unpublished ON outbox_events (id) WHERE published_at IS NULL;

CREATE TABLE idempotency_keys (
  user_id uuid NOT NULL REFERENCES users,
  key text NOT NULL,
  request_hash text NOT NULL,
  response jsonb,
  status_code int,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, key)
);

-- Service-to-service idempotency for Python -> Java internal calls (C10: budget reserve/settle, events).
-- Kept separate from user-scoped idempotency_keys so user_id remains NOT NULL REFERENCES users.
-- scope identifies the caller/run (e.g. 'run:<runId>' or 'svc:<tokenId>' for D-18 drafts/briefings).
CREATE TABLE internal_idempotency_keys (
  scope text NOT NULL,
  key text NOT NULL,
  request_hash text NOT NULL,
  response jsonb,
  status_code int,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (scope, key)
);

CREATE TABLE audit_logs (
  id bigserial PRIMARY KEY,
  workspace_id uuid,
  actor_type text NOT NULL,
  actor_id uuid,
  action text NOT NULL,
  target_type text,
  target_id uuid,
  metadata jsonb NOT NULL DEFAULT '{}',
  at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_by_ws ON audit_logs (workspace_id, at DESC);

-- Immutability guards (Architecture section 6.6).

CREATE FUNCTION prevent_audit_log_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'audit_logs is append-only; % is not permitted', TG_OP;
END;
$$;

CREATE TRIGGER audit_logs_immutable
  BEFORE UPDATE OR DELETE ON audit_logs
  FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_mutation();

CREATE FUNCTION prevent_approved_contract_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = 'superseded' THEN
    RAISE EXCEPTION 'superseded work_contracts row is immutable; % is not permitted (id=%)', TG_OP, OLD.id;
  END IF;
  IF OLD.status = 'approved' THEN
    IF TG_OP = 'DELETE' THEN
      RAISE EXCEPTION 'approved work_contracts row cannot be deleted (id=%)', OLD.id;
    END IF;
    IF NEW.status = 'superseded'
       AND NEW.id IS NOT DISTINCT FROM OLD.id
       AND NEW.task_id IS NOT DISTINCT FROM OLD.task_id
       AND NEW.version IS NOT DISTINCT FROM OLD.version
       AND NEW.plan IS NOT DISTINCT FROM OLD.plan
       AND NEW.exclusions IS NOT DISTINCT FROM OLD.exclusions
       AND NEW.assumptions IS NOT DISTINCT FROM OLD.assumptions
       AND NEW.estimate_low_micro IS NOT DISTINCT FROM OLD.estimate_low_micro
       AND NEW.estimate_high_micro IS NOT DISTINCT FROM OLD.estimate_high_micro
       AND NEW.budget_cap_micro IS NOT DISTINCT FROM OLD.budget_cap_micro
       AND NEW.base_commit_sha IS NOT DISTINCT FROM OLD.base_commit_sha
       AND NEW.content_hash IS NOT DISTINCT FROM OLD.content_hash
       AND NEW.created_at IS NOT DISTINCT FROM OLD.created_at THEN
      RETURN NEW;
    END IF;
    RAISE EXCEPTION 'approved work_contracts row is immutable except transitioning to superseded (id=%)', OLD.id;
  END IF;
  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER work_contracts_approved_immutable
  BEFORE UPDATE OR DELETE ON work_contracts
  FOR EACH ROW EXECUTE FUNCTION prevent_approved_contract_mutation();

CREATE FUNCTION prevent_approved_contract_criteria_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_status text;
BEGIN
  IF TG_OP IN ('UPDATE', 'DELETE') THEN
    SELECT status INTO v_status FROM work_contracts WHERE id = OLD.contract_id;
    IF v_status IN ('approved', 'superseded') THEN
      RAISE EXCEPTION 'contract_criteria for % contract cannot be modified (contract_id=%)', v_status, OLD.contract_id;
    END IF;
  END IF;
  IF TG_OP IN ('INSERT', 'UPDATE') THEN
    SELECT status INTO v_status FROM work_contracts WHERE id = NEW.contract_id;
    IF v_status IN ('approved', 'superseded') THEN
      RAISE EXCEPTION 'contract_criteria cannot be added to % contract (contract_id=%)', v_status, NEW.contract_id;
    END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
$$;

CREATE TRIGGER contract_criteria_approved_immutable
  BEFORE INSERT OR UPDATE OR DELETE ON contract_criteria
  FOR EACH ROW EXECUTE FUNCTION prevent_approved_contract_criteria_mutation();

CREATE FUNCTION prevent_sealed_passport_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = 'sealed' THEN
    RAISE EXCEPTION 'sealed trust_passports row is immutable; % is not permitted (id=%)', TG_OP, OLD.id;
  END IF;
  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trust_passports_sealed_immutable
  BEFORE UPDATE OR DELETE ON trust_passports
  FOR EACH ROW EXECUTE FUNCTION prevent_sealed_passport_mutation();

CREATE FUNCTION prevent_sealed_passport_item_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_status text;
BEGIN
  IF TG_OP IN ('UPDATE', 'DELETE') THEN
    SELECT status INTO v_status FROM trust_passports WHERE id = OLD.passport_id;
    IF v_status = 'sealed' THEN
      RAISE EXCEPTION 'passport_items for sealed passport cannot be modified (passport_id=%)', OLD.passport_id;
    END IF;
  END IF;
  IF TG_OP IN ('INSERT', 'UPDATE') THEN
    SELECT status INTO v_status FROM trust_passports WHERE id = NEW.passport_id;
    IF v_status = 'sealed' THEN
      RAISE EXCEPTION 'passport_items cannot be added to sealed passport (passport_id=%)', NEW.passport_id;
    END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
$$;

CREATE TRIGGER passport_items_sealed_immutable
  BEFORE INSERT OR UPDATE OR DELETE ON passport_items
  FOR EACH ROW EXECUTE FUNCTION prevent_sealed_passport_item_mutation();

CREATE FUNCTION prevent_sealed_evidence_link_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_status text;
BEGIN
  IF TG_OP IN ('UPDATE', 'DELETE') THEN
    SELECT tp.status INTO v_status
      FROM passport_items pi
      JOIN trust_passports tp ON tp.id = pi.passport_id
      WHERE pi.id = OLD.item_id;
    IF v_status = 'sealed' THEN
      RAISE EXCEPTION 'evidence_links for sealed passport cannot be modified (item_id=%)', OLD.item_id;
    END IF;
  END IF;
  IF TG_OP IN ('INSERT', 'UPDATE') THEN
    SELECT tp.status INTO v_status
      FROM passport_items pi
      JOIN trust_passports tp ON tp.id = pi.passport_id
      WHERE pi.id = NEW.item_id;
    IF v_status = 'sealed' THEN
      RAISE EXCEPTION 'evidence_links cannot be added to sealed passport (item_id=%)', NEW.item_id;
    END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
$$;

CREATE TRIGGER evidence_links_sealed_immutable
  BEFORE INSERT OR UPDATE OR DELETE ON evidence_links
  FOR EACH ROW EXECUTE FUNCTION prevent_sealed_evidence_link_mutation();
