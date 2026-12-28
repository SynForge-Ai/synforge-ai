-- SynForge AI baseline schema (Architecture section 6.2): GitHub, projects, and knowledge.

CREATE TABLE github_connections (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  installation_id bigint NOT NULL UNIQUE,
  account_login text NOT NULL,
  status text NOT NULL CHECK (status IN ('active', 'suspended', 'revoked')),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE repositories (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  connection_id uuid NOT NULL REFERENCES github_connections,
  github_repo_id bigint NOT NULL,
  full_name text NOT NULL,
  default_branch text NOT NULL,
  private boolean NOT NULL,
  access_status text NOT NULL DEFAULT 'granted' CHECK (access_status IN ('granted', 'revoked')),
  UNIQUE (workspace_id, github_repo_id)
);

CREATE TABLE webhook_deliveries (
  delivery_id text PRIMARY KEY,
  event text NOT NULL,
  payload jsonb NOT NULL,
  processed_at timestamptz,
  received_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE projects (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  repository_id uuid REFERENCES repositories,
  name text NOT NULL,
  is_sample boolean NOT NULL DEFAULT false,
  health text NOT NULL DEFAULT 'unknown' CHECK (health IN ('unknown', 'ready', 'limited', 'blocked')),
  commands jsonb NOT NULL DEFAULT '{}',
  pr_enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (is_sample OR repository_id IS NOT NULL),
  UNIQUE (workspace_id, repository_id)
);

CREATE TABLE project_analyses (
  id uuid PRIMARY KEY,
  project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
  commit_sha text,
  status text NOT NULL CHECK (status IN ('queued', 'running', 'done', 'failed')),
  briefing jsonb,
  limitations jsonb NOT NULL DEFAULT '[]',
  build_result text CHECK (build_result IN ('passed', 'failed', 'not_run')),
  test_result text CHECK (test_result IN ('passed', 'failed', 'not_run')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX project_analyses_latest ON project_analyses (project_id, created_at DESC);

CREATE TABLE knowledge_entries (
  id uuid PRIMARY KEY,
  workspace_id uuid NOT NULL REFERENCES workspaces,
  project_id uuid REFERENCES projects ON DELETE CASCADE,
  kind text NOT NULL CHECK (kind IN ('rule', 'decision', 'info')),
  title text NOT NULL,
  body text NOT NULL,
  status text NOT NULL DEFAULT 'active' CHECK (status IN ('suggested', 'active', 'archived')),
  created_by uuid REFERENCES users,
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX knowledge_by_project ON knowledge_entries (project_id, kind) WHERE status = 'active';
