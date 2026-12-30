-- SynForge AI baseline schema (Architecture section 6.4): execution and collaboration.

CREATE TABLE task_runs (
  id uuid PRIMARY KEY,
  task_id uuid NOT NULL REFERENCES tasks,
  contract_id uuid NOT NULL REFERENCES work_contracts,
  attempt int NOT NULL,
  status text NOT NULL CHECK (status IN ('queued', 'running', 'paused', 'waiting', 'succeeded', 'failed', 'cancelled')),
  stage text CHECK (stage IN ('understand', 'plan', 'code', 'test', 'finalize')),
  branch text NOT NULL,
  base_commit_sha text NOT NULL,
  head_commit_sha text,
  checkpoint jsonb,
  error_code text,
  last_seq bigint NOT NULL DEFAULT 0,
  started_at timestamptz,
  ended_at timestamptz,
  UNIQUE (task_id, attempt)
);
CREATE UNIQUE INDEX one_active_run ON task_runs (task_id)
  WHERE status IN ('queued', 'running', 'paused', 'waiting');

CREATE TABLE run_steps (
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES task_runs ON DELETE CASCADE,
  employee_id uuid NOT NULL REFERENCES ai_employees,
  seq int NOT NULL,
  stage text NOT NULL,
  summary text,
  status text NOT NULL,
  started_at timestamptz NOT NULL DEFAULT now(),
  ended_at timestamptz,
  UNIQUE (run_id, seq)
);

CREATE TABLE tool_calls (
  id uuid PRIMARY KEY,
  step_id uuid NOT NULL REFERENCES run_steps ON DELETE CASCADE,
  tool text NOT NULL,
  args_redacted jsonb NOT NULL,
  decision text NOT NULL CHECK (decision IN ('allowed', 'denied', 'needs_approval')),
  exit_code int,
  duration_ms int,
  output_artifact_id uuid,
  idempotency_key text NOT NULL UNIQUE,
  request_hash text NOT NULL,
  response jsonb,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE activity_events (
  run_id uuid NOT NULL REFERENCES task_runs ON DELETE CASCADE,
  seq bigint NOT NULL,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  employee_id uuid REFERENCES ai_employees,
  type text NOT NULL,
  stage text,
  payload jsonb NOT NULL,
  at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (run_id, seq)
);

CREATE TABLE handoffs (
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES task_runs ON DELETE CASCADE,
  from_employee_id uuid NOT NULL REFERENCES ai_employees,
  to_employee_id uuid NOT NULL REFERENCES ai_employees,
  round int NOT NULL,
  payload jsonb NOT NULL,
  status text NOT NULL CHECK (status IN ('pending', 'accepted', 'completed', 'escalated')),
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (from_employee_id <> to_employee_id)
);

CREATE TABLE task_findings (
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES task_runs ON DELETE CASCADE,
  raised_by uuid REFERENCES ai_employees,
  handoff_id uuid REFERENCES handoffs,
  severity text NOT NULL CHECK (severity IN ('info', 'low', 'medium', 'high', 'critical')),
  description text NOT NULL,
  location text,
  status text NOT NULL CHECK (status IN ('open', 'fixed', 'accepted_risk', 'escalated'))
);

CREATE TABLE commits (
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES task_runs,
  sha text NOT NULL,
  parent_sha text NOT NULL,
  message text NOT NULL,
  files jsonb NOT NULL,
  pushed_at timestamptz,
  UNIQUE (run_id, sha)
);

CREATE TABLE artifacts (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  run_id uuid REFERENCES task_runs,
  kind text NOT NULL CHECK (kind IN ('diff', 'log', 'test_report', 'scan_report', 'doc', 'passport_json')),
  storage_key text NOT NULL UNIQUE,
  sha256 text NOT NULL,
  size_bytes bigint NOT NULL,
  expires_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE tool_calls ADD CONSTRAINT tool_output_fk
  FOREIGN KEY (output_artifact_id) REFERENCES artifacts;

CREATE TABLE check_results (
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES task_runs,
  criterion_id uuid REFERENCES contract_criteria,
  kind text NOT NULL CHECK (kind IN (
    'build', 'test', 'lint', 'secret_scan', 'dependency_audit', 'static_analysis', 'agent_review'
  )),
  command text,
  commit_sha text NOT NULL,
  baseline_status text,
  status text NOT NULL CHECK (status IN ('passed', 'failed', 'error', 'not_run')),
  not_run_reason text,
  artifact_id uuid REFERENCES artifacts,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX checks_by_run ON check_results (run_id, kind);
