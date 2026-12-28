-- SynForge AI baseline schema (Architecture section 6.3): employees, tasks, and work contracts.

CREATE TABLE role_templates (
  id uuid PRIMARY KEY,
  key text NOT NULL,
  version int NOT NULL,
  definition jsonb NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  UNIQUE (key, version)
);

CREATE TABLE ai_employees (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  role_template_id uuid NOT NULL REFERENCES role_templates,
  name text NOT NULL,
  status text NOT NULL CHECK (status IN ('first_day', 'available', 'busy', 'paused', 'removed')),
  first_day_completed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX employees_ws ON ai_employees (workspace_id, status);

CREATE TABLE employee_project_access (
  employee_id uuid NOT NULL REFERENCES ai_employees,
  project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
  granted_by uuid NOT NULL REFERENCES users,
  revoked_at timestamptz,
  PRIMARY KEY (employee_id, project_id)
);

CREATE TABLE permission_grants (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  employee_id uuid NOT NULL REFERENCES ai_employees,
  project_id uuid REFERENCES projects ON DELETE CASCADE,
  capability text NOT NULL CHECK (capability IN (
    'repo.read', 'repo.write', 'command.run', 'network.packages', 'pr.create', 'ci.read'
  )),
  constraints jsonb NOT NULL DEFAULT '{}',
  granted_by uuid NOT NULL REFERENCES users,
  granted_at timestamptz NOT NULL DEFAULT now(),
  revoked_at timestamptz
);
CREATE INDEX grants_active ON permission_grants (employee_id, project_id) WHERE revoked_at IS NULL;

CREATE TABLE tasks (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  project_id uuid NOT NULL REFERENCES projects,
  created_by uuid NOT NULL REFERENCES users,
  title text NOT NULL,
  request text NOT NULL,
  is_demo boolean NOT NULL DEFAULT false,
  priority int NOT NULL DEFAULT 0,
  state text NOT NULL CHECK (state IN (
    'draft', 'contract_pending', 'approved', 'queued', 'running',
    'paused', 'needs_input', 'ready_for_review', 'changes_requested', 'approved_result',
    'pr_created', 'merged', 'rejected', 'cancelled', 'failed'
  )),
  state_reason text,
  version int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX tasks_board ON tasks (workspace_id, state, updated_at DESC);

CREATE TABLE task_participants (
  task_id uuid NOT NULL REFERENCES tasks ON DELETE CASCADE,
  employee_id uuid NOT NULL REFERENCES ai_employees,
  duty text NOT NULL CHECK (duty IN ('lead', 'bug_hunter', 'qa', 'security', 'devops', 'docs')),
  PRIMARY KEY (task_id, employee_id)
);

CREATE TABLE task_messages (
  id uuid PRIMARY KEY,
  task_id uuid NOT NULL REFERENCES tasks ON DELETE CASCADE,
  author_type text NOT NULL CHECK (author_type IN ('user', 'employee', 'system')),
  author_user_id uuid REFERENCES users,
  author_employee_id uuid REFERENCES ai_employees,
  kind text NOT NULL CHECK (kind IN ('request', 'question', 'answer', 'guidance', 'note')),
  body text NOT NULL,
  consumed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX task_messages_thread ON task_messages (task_id, created_at);

CREATE TABLE task_state_history (
  id bigserial PRIMARY KEY,
  task_id uuid NOT NULL REFERENCES tasks ON DELETE CASCADE,
  from_state text,
  to_state text NOT NULL,
  actor_type text NOT NULL,
  actor_id uuid,
  reason text,
  at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE work_contracts (
  id uuid PRIMARY KEY,
  task_id uuid NOT NULL REFERENCES tasks ON DELETE CASCADE,
  version int NOT NULL,
  status text NOT NULL CHECK (status IN ('draft', 'proposed', 'approved', 'rejected', 'superseded')),
  plan jsonb NOT NULL,
  exclusions jsonb NOT NULL,
  assumptions jsonb NOT NULL DEFAULT '[]',
  estimate_low_micro bigint NOT NULL,
  estimate_high_micro bigint NOT NULL,
  budget_cap_micro bigint NOT NULL,
  base_commit_sha text NOT NULL,
  content_hash text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (estimate_low_micro <= estimate_high_micro),
  UNIQUE (task_id, version)
);
CREATE UNIQUE INDEX one_approved_contract ON work_contracts (task_id) WHERE status = 'approved';

CREATE TABLE contract_criteria (
  id uuid PRIMARY KEY,
  contract_id uuid NOT NULL REFERENCES work_contracts ON DELETE CASCADE,
  position int NOT NULL,
  statement text NOT NULL,
  method text NOT NULL CHECK (method IN ('test', 'build', 'scan', 'review', 'manual')),
  UNIQUE (contract_id, position)
);
