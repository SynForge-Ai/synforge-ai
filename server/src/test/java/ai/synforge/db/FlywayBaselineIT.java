package ai.synforge.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class FlywayBaselineIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
            .withDatabaseName("synforge")
            .withUsername("synforge")
            .withPassword("synforge-test");

    private static final Set<String> EXPECTED_TABLES = Set.of(
            // Identity & workspaces (V1)
            "users", "auth_identities", "email_codes", "sessions", "workspaces", "memberships", "onboarding_profiles",
            // GitHub, projects, knowledge (V2)
            "github_connections", "repositories", "webhook_deliveries", "projects", "project_analyses",
            "knowledge_entries",
            // Employees, tasks, contracts (V3)
            "role_templates", "ai_employees", "employee_project_access", "permission_grants", "tasks",
            "task_participants", "task_messages", "task_state_history", "work_contracts", "contract_criteria",
            // Execution & collaboration (V4)
            "task_runs", "run_steps", "tool_calls", "activity_events", "handoffs", "task_findings", "commits",
            "artifacts", "check_results",
            // Approvals, trust, delivery, ops (V5)
            "approvals", "review_comments", "pull_requests", "trust_passports", "passport_items", "evidence_links",
            "notifications", "notification_preferences", "push_subscriptions", "usage_records", "spending_limits",
            "jobs", "outbox_events", "idempotency_keys", "internal_idempotency_keys", "audit_logs");

    @BeforeAll
    static void migrate() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
        Flyway flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
        MigrateResult result = flyway.migrate();
        assertThat(result.success).isTrue();
        assertThat(result.migrationsExecuted).isEqualTo(8);
        flyway.validate();
    }

    @Test
    void createsAllSection6TablesAndJobsWorkspaceColumn() throws Exception {
        Set<String> actualTables = new TreeSet<>();
        try (Connection conn = open();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT table_name FROM information_schema.tables "
                                + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                                + "AND table_name <> 'flyway_schema_history'");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                actualTables.add(rs.getString(1));
            }
        }
        assertThat(actualTables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);

        try (Connection conn = open();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable FROM information_schema.columns "
                                + "WHERE table_schema = 'public' AND table_name = 'jobs' AND column_name = 'workspace_id'");
                ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("uuid");
            assertThat(rs.getString("is_nullable")).isEqualTo("YES");
        }

        // D-12: work_contracts.risks jsonb NOT NULL DEFAULT '[]'
        try (Connection conn = open();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                                + "WHERE table_schema = 'public' AND table_name = 'work_contracts' AND column_name = 'risks'");
                ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("jsonb");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
            assertThat(rs.getString("column_default")).contains("[]");
        }

        // C6-03: work_contracts.excluded_paths jsonb NOT NULL DEFAULT '[]'
        try (Connection conn = open();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT data_type, is_nullable, column_default FROM information_schema.columns "
                                + "WHERE table_schema = 'public' AND table_name = 'work_contracts' AND column_name = 'excluded_paths'");
                ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("data_type")).isEqualTo("jsonb");
            assertThat(rs.getString("is_nullable")).isEqualTo("NO");
            assertThat(rs.getString("column_default")).contains("[]");
        }
    }

    @Test
    void enforcesCoreConstraintsAndPartialUniqueIndexes() throws Exception {
        try (Connection conn = open()) {
            conn.setAutoCommit(false);
            try {
                UUID ws = UUID.randomUUID();
                UUID user = UUID.randomUUID();
                UUID project = UUID.randomUUID();
                UUID role = UUID.randomUUID();
                UUID emp1 = UUID.randomUUID();
                UUID emp2 = UUID.randomUUID();
                UUID task = UUID.randomUUID();
                UUID contract1 = UUID.randomUUID();
                UUID contract2 = UUID.randomUUID();
                UUID run1 = UUID.randomUUID();
                UUID run2 = UUID.randomUUID();
                UUID artifact = UUID.randomUUID();
                UUID passport = UUID.randomUUID();

                exec(conn, "INSERT INTO workspaces (id, name) VALUES ('" + ws + "', 'WS')");
                exec(conn, "INSERT INTO users (id, email) VALUES ('" + user + "', 'Dev@Example.com')");

                // Case-insensitive unique email
                assertSqlFails(conn, "INSERT INTO users (id, email) VALUES ('" + UUID.randomUUID() + "', 'dev@example.com')");

                // Non-sample project requires repository_id
                assertSqlFails(conn, "INSERT INTO projects (id, workspace_id, name, is_sample) VALUES ('"
                        + UUID.randomUUID() + "', '" + ws + "', 'NoRepo', false)");

                // Sample project allows NULL repository_id
                exec(conn, "INSERT INTO projects (id, workspace_id, name, is_sample) VALUES ('"
                        + project + "', '" + ws + "', 'Sample', true)");

                // email_codes attempts <= 5
                assertSqlFails(conn, "INSERT INTO email_codes (id, email, code_hash, expires_at, attempts) VALUES ('"
                        + UUID.randomUUID() + "', 'a@b.com', 'h', now() + interval '10 min', 6)");

                // Employees
                exec(conn, "INSERT INTO role_templates (id, key, version, definition) VALUES ('"
                        + role + "', 'software_engineer', 1, '{}'::jsonb)");
                exec(conn, "INSERT INTO ai_employees (id, workspace_id, role_template_id, name, status) VALUES ('"
                        + emp1 + "', '" + ws + "', '" + role + "', 'E1', 'available')");
                exec(conn, "INSERT INTO ai_employees (id, workspace_id, role_template_id, name, status) VALUES ('"
                        + emp2 + "', '" + ws + "', '" + role + "', 'E2', 'available')");

                // Task
                exec(conn, "INSERT INTO tasks (id, workspace_id, project_id, created_by, title, request, state) "
                        + "VALUES ('" + task + "', '" + ws + "', '" + project + "', '" + user + "', 'T', 'Fix bug', 'approved')");

                // Contract estimate bounds
                assertSqlFails(conn, "INSERT INTO work_contracts (id, task_id, version, status, plan, exclusions, "
                        + "estimate_low_micro, estimate_high_micro, budget_cap_micro, base_commit_sha, content_hash) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + task + "', 1, 'draft', '{}', '[]', 200, 100, 500, 'abc', 'h')");

                // One approved contract per task
                exec(conn, "INSERT INTO work_contracts (id, task_id, version, status, plan, exclusions, "
                        + "estimate_low_micro, estimate_high_micro, budget_cap_micro, base_commit_sha, content_hash) "
                        + "VALUES ('" + contract1 + "', '" + task + "', 1, 'approved', '{}', '[]', 100, 200, 500, 'abc', 'h1')");
                assertSqlFails(conn, "INSERT INTO work_contracts (id, task_id, version, status, plan, exclusions, "
                        + "estimate_low_micro, estimate_high_micro, budget_cap_micro, base_commit_sha, content_hash) "
                        + "VALUES ('" + contract2 + "', '" + task + "', 2, 'approved', '{}', '[]', 100, 200, 500, 'abc', 'h2')");

                // One active run per task
                exec(conn, "INSERT INTO task_runs (id, task_id, contract_id, attempt, status, branch, base_commit_sha) "
                        + "VALUES ('" + run1 + "', '" + task + "', '" + contract1 + "', 1, 'queued', 'synforge/t1', 'abc')");
                assertSqlFails(conn, "INSERT INTO task_runs (id, task_id, contract_id, attempt, status, branch, base_commit_sha) "
                        + "VALUES ('" + run2 + "', '" + task + "', '" + contract1 + "', 2, 'running', 'synforge/t1', 'abc')");

                // Handoff cannot target itself
                assertSqlFails(conn, "INSERT INTO handoffs (id, run_id, from_employee_id, to_employee_id, round, payload, status) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + run1 + "', '" + emp1 + "', '" + emp1 + "', 1, '{}', 'pending')");

                // Approval decision requires decided_by and decided_at
                assertSqlFails(conn, "INSERT INTO approvals (id, workspace_id, task_id, kind, subject, status) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + ws + "', '" + task + "', 'result', '{}', 'approved')");

                // Passport item not_verified requires reason
                exec(conn, "INSERT INTO artifacts (id, workspace_id, run_id, kind, storage_key, sha256, size_bytes) "
                        + "VALUES ('" + artifact + "', '" + ws + "', '" + run1 + "', 'passport_json', 'k/1', 'sha', 10)");
                exec(conn, "INSERT INTO trust_passports (id, workspace_id, task_id, run_id, version, status, "
                        + "document_artifact_id, content_hash, signature, key_id) "
                        + "VALUES ('" + passport + "', '" + ws + "', '" + task + "', '" + run1 + "', 1, 'issued', '"
                        + artifact + "', 'ch', 'sig', 'k1')");
                assertSqlFails(conn, "INSERT INTO passport_items (id, passport_id, statement, label) VALUES ('"
                        + UUID.randomUUID() + "', '" + passport + "', 'Check copy', 'not_verified')");

                // Spending limit unique when employee_id IS NULL
                exec(conn, "INSERT INTO spending_limits (id, workspace_id, employee_id, period, period_start, limit_micro) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + ws + "', NULL, 'month', DATE '2026-12-01', 1000)");
                assertSqlFails(conn, "INSERT INTO spending_limits (id, workspace_id, employee_id, period, period_start, limit_micro) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + ws + "', NULL, 'month', DATE '2026-12-01', 2000)");

                // Job dedupe while queued
                exec(conn, "INSERT INTO jobs (id, workspace_id, type, payload, status, max_attempts, dedupe_key) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + ws + "', 'task_run', '{}', 'queued', 2, 'run:1')");
                assertSqlFails(conn, "INSERT INTO jobs (id, workspace_id, type, payload, status, max_attempts, dedupe_key) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + ws + "', 'task_run', '{}', 'queued', 2, 'run:1')");

                // Internal idempotency keys unique per (scope, key), allowed across distinct scopes
                exec(conn, "INSERT INTO internal_idempotency_keys (scope, key, request_hash, status_code) "
                        + "VALUES ('run:" + run1 + "', 'k-1', 'hash-a', 200)");
                exec(conn, "INSERT INTO internal_idempotency_keys (scope, key, request_hash, status_code) "
                        + "VALUES ('svc:tok-1', 'k-1', 'hash-a', 200)");
                assertSqlFails(conn, "INSERT INTO internal_idempotency_keys (scope, key, request_hash, status_code) "
                        + "VALUES ('run:" + run1 + "', 'k-1', 'hash-b', 200)");

                // tool_calls requires request_hash and accepts nullable response jsonb
                UUID step1 = UUID.randomUUID();
                exec(conn, "INSERT INTO run_steps (id, run_id, employee_id, seq, stage, status) "
                        + "VALUES ('" + step1 + "', '" + run1 + "', '" + emp1 + "', 1, 'code', 'running')");
                assertSqlFails(conn, "INSERT INTO tool_calls (id, step_id, tool, args_redacted, decision, idempotency_key) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + step1 + "', 'read_file', '{}', 'allowed', '" + run1 + ":1')");
                UUID tc1 = UUID.randomUUID();
                exec(conn, "INSERT INTO tool_calls (id, step_id, tool, args_redacted, decision, idempotency_key, request_hash) "
                        + "VALUES ('" + tc1 + "', '" + step1 + "', 'read_file', '{}', 'allowed', '" + run1 + ":1', 'req-h1')");
                exec(conn, "UPDATE tool_calls SET response = '{\"ok\":true}'::jsonb WHERE id = '" + tc1 + "'");
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    void enforcesImmutabilityTriggers() throws Exception {
        try (Connection conn = open()) {
            conn.setAutoCommit(false);
            try {
                UUID ws = UUID.randomUUID();
                UUID user = UUID.randomUUID();
                UUID project = UUID.randomUUID();
                UUID task = UUID.randomUUID();
                UUID contract = UUID.randomUUID();
                UUID contractV2 = UUID.randomUUID();
                UUID run = UUID.randomUUID();
                UUID artifact = UUID.randomUUID();
                UUID approval = UUID.randomUUID();
                UUID passport = UUID.randomUUID();
                UUID item = UUID.randomUUID();

                exec(conn, "INSERT INTO workspaces (id, name) VALUES ('" + ws + "', 'WS')");
                exec(conn, "INSERT INTO users (id, email) VALUES ('" + user + "', 'imm@example.com')");
                exec(conn, "INSERT INTO projects (id, workspace_id, name, is_sample) VALUES ('"
                        + project + "', '" + ws + "', 'Sample', true)");
                exec(conn, "INSERT INTO tasks (id, workspace_id, project_id, created_by, title, request, state) "
                        + "VALUES ('" + task + "', '" + ws + "', '" + project + "', '" + user + "', 'T', 'Req', 'approved')");

                // Draft contract allows criteria, then once approved both are locked
                exec(conn, "INSERT INTO work_contracts (id, task_id, version, status, plan, exclusions, "
                        + "estimate_low_micro, estimate_high_micro, budget_cap_micro, base_commit_sha, content_hash) "
                        + "VALUES ('" + contract + "', '" + task + "', 1, 'proposed', '{}', '[]', 100, 200, 500, 'abc', 'h1')");
                exec(conn, "INSERT INTO contract_criteria (id, contract_id, position, statement, method) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + contract + "', 1, 'Tests pass', 'test')");
                exec(conn, "UPDATE work_contracts SET status = 'approved' WHERE id = '" + contract + "'");

                assertSqlFails(conn, "UPDATE work_contracts SET budget_cap_micro = 999 WHERE id = '" + contract + "'");
                assertSqlFails(conn, "UPDATE work_contracts SET status = 'superseded', risks = '[\"tampered\"]'::jsonb WHERE id = '" + contract + "'");
                assertSqlFails(conn, "UPDATE work_contracts SET status = 'superseded', excluded_paths = '[\"**/*.java\"]'::jsonb WHERE id = '" + contract + "'");
                assertSqlFails(conn, "DELETE FROM work_contracts WHERE id = '" + contract + "'");
                assertSqlFails(conn, "INSERT INTO contract_criteria (id, contract_id, position, statement, method) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + contract + "', 2, 'Extra', 'review')");

                // Approved contract may transition to superseded so a new version can be approved,
                // and once superseded both the contract and its criteria remain immutable.
                exec(conn, "UPDATE work_contracts SET status = 'superseded' WHERE id = '" + contract + "'");
                assertSqlFails(conn, "UPDATE work_contracts SET budget_cap_micro = 999 WHERE id = '" + contract + "'");
                assertSqlFails(conn, "UPDATE work_contracts SET status = 'approved' WHERE id = '" + contract + "'");
                assertSqlFails(conn, "DELETE FROM work_contracts WHERE id = '" + contract + "'");
                assertSqlFails(conn, "UPDATE contract_criteria SET statement = 'Tampered' WHERE contract_id = '" + contract + "'");
                assertSqlFails(conn, "DELETE FROM contract_criteria WHERE contract_id = '" + contract + "'");
                assertSqlFails(conn, "INSERT INTO contract_criteria (id, contract_id, position, statement, method) "
                        + "VALUES ('" + UUID.randomUUID() + "', '" + contract + "', 2, 'Extra', 'review')");
                exec(conn, "INSERT INTO work_contracts (id, task_id, version, status, plan, exclusions, "
                        + "estimate_low_micro, estimate_high_micro, budget_cap_micro, base_commit_sha, content_hash) "
                        + "VALUES ('" + contractV2 + "', '" + task + "', 2, 'approved', '{}', '[]', 100, 200, 500, 'abc', 'h2')");

                // Sealed passport, items, and evidence links are locked
                exec(conn, "INSERT INTO task_runs (id, task_id, contract_id, attempt, status, branch, base_commit_sha) "
                        + "VALUES ('" + run + "', '" + task + "', '" + contractV2 + "', 1, 'succeeded', 'synforge/t1', 'abc')");
                exec(conn, "INSERT INTO artifacts (id, workspace_id, run_id, kind, storage_key, sha256, size_bytes) "
                        + "VALUES ('" + artifact + "', '" + ws + "', '" + run + "', 'passport_json', 'k/seal', 'sha', 42)");
                exec(conn, "INSERT INTO approvals (id, workspace_id, task_id, kind, subject, status, decided_by, decided_at) "
                        + "VALUES ('" + approval + "', '" + ws + "', '" + task + "', 'result', '{}', 'approved', '"
                        + user + "', now())");
                exec(conn, "INSERT INTO trust_passports (id, workspace_id, task_id, run_id, version, status, "
                        + "document_artifact_id, content_hash, signature, key_id) "
                        + "VALUES ('" + passport + "', '" + ws + "', '" + task + "', '" + run + "', 1, 'issued', '"
                        + artifact + "', 'ch', 'sig', 'k1')");
                exec(conn, "INSERT INTO passport_items (id, passport_id, statement, label) VALUES ('"
                        + item + "', '" + passport + "', 'S1', 'proven')");
                exec(conn, "INSERT INTO evidence_links (item_id, artifact_id) VALUES ('" + item + "', '" + artifact + "')");
                exec(conn, "UPDATE trust_passports SET status = 'sealed', decision_approval_id = '" + approval
                        + "', sealed_at = now() WHERE id = '" + passport + "'");

                assertSqlFails(conn, "UPDATE trust_passports SET signature = 'tampered' WHERE id = '" + passport + "'");
                assertSqlFails(conn, "DELETE FROM trust_passports WHERE id = '" + passport + "'");
                assertSqlFails(conn, "UPDATE passport_items SET label = 'checked' WHERE id = '" + item + "'");
                assertSqlFails(conn, "DELETE FROM evidence_links WHERE item_id = '" + item + "'");

                // audit_logs is append-only
                exec(conn, "INSERT INTO audit_logs (workspace_id, actor_type, actor_id, action) VALUES ('"
                        + ws + "', 'user', '" + user + "', 'test.event')");
                assertSqlFails(conn, "UPDATE audit_logs SET action = 'tampered'");
                assertSqlFails(conn, "DELETE FROM audit_logs");
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    void isolatesSynforgeAgentsRoleToCheckpointSchema() throws Exception {
        String agentPassword = "pw-" + UUID.randomUUID();
        try (Connection admin = open()) {
            // Confirm role flags are locked down and starts without LOGIN privilege.
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT rolsuper, rolcreatedb, rolcreaterole, rolcanlogin, rolinherit, rolreplication, rolbypassrls "
                            + "FROM pg_roles WHERE rolname = 'synforge_agents'");
                    ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getBoolean("rolsuper")).isFalse();
                assertThat(rs.getBoolean("rolcreatedb")).isFalse();
                assertThat(rs.getBoolean("rolcreaterole")).isFalse();
                assertThat(rs.getBoolean("rolcanlogin")).isFalse();
                assertThat(rs.getBoolean("rolinherit")).isFalse();
                assertThat(rs.getBoolean("rolreplication")).isFalse();
                assertThat(rs.getBoolean("rolbypassrls")).isFalse();
            }

            // Create a table in public AFTER V8 to prove ALTER DEFAULT PRIVILEGES locks down future tables.
            exec(admin, "CREATE TABLE public.future_platform_table (id int PRIMARY KEY)");
            // Enable LOGIN temporarily with a random password to test live session isolation.
            exec(admin, "ALTER ROLE synforge_agents LOGIN PASSWORD '" + agentPassword + "'");

            try (Connection agent = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "synforge_agents", agentPassword)) {
                try (Statement stmt = agent.createStatement();
                        ResultSet rs = stmt.executeQuery("SELECT current_schema()")) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString(1)).isEqualTo("agents_checkpoints");
                }

                // Agent role cannot read, insert into, or create objects in public, or create new schemas.
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.users");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.tasks");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.work_contracts");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.audit_logs");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.internal_idempotency_keys");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.flyway_schema_history");
                assertSqlFailsAutocommit(agent, "SELECT count(*) FROM public.future_platform_table");
                assertSqlFailsAutocommit(agent, "INSERT INTO public.workspaces (id, name) VALUES ('" + UUID.randomUUID() + "', 'Hack')");
                assertSqlFailsAutocommit(agent, "CREATE TABLE public.agent_escape (id int)");
                assertSqlFailsAutocommit(agent, "CREATE SCHEMA agent_escape_schema");

                // Unqualified DDL/DML works inside agents_checkpoints.
                exec(agent, "CREATE TABLE checkpoints (thread_id text PRIMARY KEY, state jsonb NOT NULL)");
                exec(agent, "INSERT INTO checkpoints (thread_id, state) VALUES ('run-1', '{\"step\":1}'::jsonb)");
                try (PreparedStatement ps = agent.prepareStatement(
                        "SELECT schemaname FROM pg_tables WHERE tablename = 'checkpoints'");
                        ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString(1)).isEqualTo("agents_checkpoints");
                }
                exec(agent, "UPDATE checkpoints SET state = '{\"step\":2}'::jsonb WHERE thread_id = 'run-1'");
                exec(agent, "DELETE FROM checkpoints WHERE thread_id = 'run-1'");
                exec(agent, "DROP TABLE checkpoints");
            } finally {
                exec(admin, "ALTER ROLE synforge_agents NOLOGIN PASSWORD NULL");
                exec(admin, "DROP TABLE IF EXISTS public.future_platform_table");
            }
        }
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static void exec(Connection conn, String sql) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    private static void assertSqlFails(Connection conn, String sql) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SAVEPOINT sp_check");
            assertThatThrownBy(() -> stmt.execute(sql)).isInstanceOf(SQLException.class);
            stmt.execute("ROLLBACK TO SAVEPOINT sp_check");
            stmt.execute("RELEASE SAVEPOINT sp_check");
        }
    }

    private static void assertSqlFailsAutocommit(Connection conn, String sql) {
        try (Statement stmt = conn.createStatement()) {
            assertThatThrownBy(() -> stmt.execute(sql)).isInstanceOf(SQLException.class);
        } catch (SQLException e) {
            throw new AssertionError("Failed to prepare statement", e);
        }
    }
}
