-- Dedicated schema and least-privilege role for the Python LangGraph checkpointer (Reference section 9.8).
-- No password is stored in migrations: local Docker Compose sets LOGIN + password via agents-db-init,
-- and staging/production manage credentials through secrets management.

CREATE SCHEMA IF NOT EXISTS agents_checkpoints;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'synforge_agents') THEN
    CREATE ROLE synforge_agents NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOINHERIT;
  ELSE
    ALTER ROLE synforge_agents NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOINHERIT;
  END IF;
END
$$;

-- Restrict database-level object creation while permitting CONNECT.
DO $$
BEGIN
  EXECUTE format('REVOKE CREATE ON DATABASE %I FROM PUBLIC', current_database());
  EXECUTE format('REVOKE CREATE ON DATABASE %I FROM synforge_agents', current_database());
  EXECUTE format('GRANT CONNECT ON DATABASE %I TO synforge_agents', current_database());
END
$$;

-- Deny all access to platform objects in schema public (existing and future).
REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON SCHEMA public FROM synforge_agents;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM synforge_agents;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM synforge_agents;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM synforge_agents;

ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM PUBLIC, synforge_agents;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM PUBLIC, synforge_agents;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM PUBLIC, synforge_agents;

-- Grant checkpoint schema access only, and default search_path to agents_checkpoints.
REVOKE ALL ON SCHEMA agents_checkpoints FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA agents_checkpoints TO synforge_agents;
ALTER ROLE synforge_agents SET search_path TO agents_checkpoints;
