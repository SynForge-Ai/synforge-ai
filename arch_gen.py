
from pathlib import Path

ROOT = Path(".")

# Complete SynForge project structure
DIRS = [
    "apps/web/public",
    "apps/web/src/app",
    "apps/web/src/layouts",

    "apps/web/src/features/marketing",
    "apps/web/src/features/auth",
    "apps/web/src/features/onboarding",
    "apps/web/src/features/github",
    "apps/web/src/features/projects",
    "apps/web/src/features/dashboard",
    "apps/web/src/features/employees",
    "apps/web/src/features/firstday",
    "apps/web/src/features/tasks",
    "apps/web/src/features/contracts",
    "apps/web/src/features/timeline",
    "apps/web/src/features/collaboration",
    "apps/web/src/features/controlroom",
    "apps/web/src/features/passport",
    "apps/web/src/features/review",
    "apps/web/src/features/notifications",
    "apps/web/src/features/knowledge",
    "apps/web/src/features/settings",

    "apps/web/src/shared/ui",
    "apps/web/src/shared/api/generated",
    "apps/web/src/shared/realtime",

    "server/src/main/java/ai/synforge/common",
    "server/src/main/java/ai/synforge/security",
    "server/src/main/java/ai/synforge/identity",
    "server/src/main/java/ai/synforge/github",
    "server/src/main/java/ai/synforge/project",
    "server/src/main/java/ai/synforge/employee",
    "server/src/main/java/ai/synforge/task",
    "server/src/main/java/ai/synforge/contract",
    "server/src/main/java/ai/synforge/orchestration",
    "server/src/main/java/ai/synforge/agentclient",
    "server/src/main/java/ai/synforge/tools",
    "server/src/main/java/ai/synforge/sandbox",
    "server/src/main/java/ai/synforge/evidence",
    "server/src/main/java/ai/synforge/review",
    "server/src/main/java/ai/synforge/controlroom",
    "server/src/main/java/ai/synforge/notification",
    "server/src/main/java/ai/synforge/usage",
    "server/src/main/java/ai/synforge/events",
    "server/src/main/java/ai/synforge/jobs",
    "server/src/main/java/ai/synforge/audit",

    "server/src/main/resources/db/migration",
    "server/src/main/resources/roles",
    "server/src/main/resources/prompts",
    "server/src/main/resources/rules",
    "server/src/test",

    "agents/graphs",
    "agents/roles",
    "agents/tools",
    "agents/llm",
    "agents/tests",

    "runner/src/main/java/ai/synforge/runner",
    "runner/images",

    "contracts/events",
    "contracts/llm",
    "contracts/fixtures",

    "e2e/sample-repos",
    "e2e/ai-eval",

    "infra",
    ".github/workflows",
    "docs",
]

FILES = [
    "apps/web/public/manifest.webmanifest",

    "apps/web/src/app/main.tsx",
    "apps/web/src/app/router.tsx",
    "apps/web/src/app/guards.tsx",
    "apps/web/src/app/providers.tsx",

    "apps/web/src/layouts/PublicLayout.tsx",
    "apps/web/src/layouts/AppLayout.tsx",
    "apps/web/src/layouts/MobileNav.tsx",

    "apps/web/src/shared/ui/Button.tsx",
    "apps/web/src/shared/ui/Card.tsx",
    "apps/web/src/shared/ui/ConfirmDialog.tsx",
    "apps/web/src/shared/ui/StatusBadge.tsx",
    "apps/web/src/shared/ui/EmptyState.tsx",

    "apps/web/src/shared/api/client.ts",
    "apps/web/src/shared/api/generated/.gitkeep",
    "apps/web/src/shared/realtime/eventStream.ts",
    "apps/web/src/sw.ts",

    "apps/web/package.json",
    "apps/web/vite.config.ts",

    "server/pom.xml",
    "server/src/main/java/ai/synforge/SynForgeApplication.java",

    "server/src/main/java/ai/synforge/common/ApiError.java",
    "server/src/main/java/ai/synforge/common/ErrorHandler.java",
    "server/src/main/java/ai/synforge/common/Idempotency.java",
    "server/src/main/java/ai/synforge/common/Paging.java",
    "server/src/main/java/ai/synforge/common/Ids.java",

    "server/src/main/java/ai/synforge/security/SecurityConfig.java",
    "server/src/main/java/ai/synforge/security/SessionFilter.java",
    "server/src/main/java/ai/synforge/security/PolicyEngine.java",
    "server/src/main/java/ai/synforge/security/RateLimiter.java",

    "server/src/main/java/ai/synforge/identity/AuthController.java",
    "server/src/main/java/ai/synforge/identity/OAuthService.java",
    "server/src/main/java/ai/synforge/identity/EmailCodeService.java",
    "server/src/main/java/ai/synforge/identity/WorkspaceService.java",

    "server/src/main/java/ai/synforge/github/GitHubAppAuth.java",
    "server/src/main/java/ai/synforge/github/GitHubClient.java",
    "server/src/main/java/ai/synforge/github/WebhookController.java",
    "server/src/main/java/ai/synforge/github/GitService.java",

    "server/src/main/java/ai/synforge/project/ProjectController.java",
    "server/src/main/java/ai/synforge/project/AnalysisJobHandler.java",
    "server/src/main/java/ai/synforge/project/BriefingService.java",
    "server/src/main/java/ai/synforge/project/KnowledgeService.java",

    "server/src/main/java/ai/synforge/employee/EmployeeController.java",
    "server/src/main/java/ai/synforge/employee/RoleCatalog.java",
    "server/src/main/java/ai/synforge/employee/PermissionService.java",
    "server/src/main/java/ai/synforge/employee/FirstDayService.java",

    "server/src/main/java/ai/synforge/task/TaskController.java",
    "server/src/main/java/ai/synforge/task/TaskService.java",
    "server/src/main/java/ai/synforge/task/TaskStateMachine.java",

    "server/src/main/java/ai/synforge/contract/ContractController.java",
    "server/src/main/java/ai/synforge/contract/ContractGenerator.java",
    "server/src/main/java/ai/synforge/contract/ApprovalService.java",
    "server/src/main/java/ai/synforge/contract/CostEstimator.java",

    "server/src/main/java/ai/synforge/orchestration/Orchestrator.java",
    "server/src/main/java/ai/synforge/orchestration/Coordinator.java",
    "server/src/main/java/ai/synforge/orchestration/HandoffService.java",
    "server/src/main/java/ai/synforge/orchestration/RunJobHandler.java",

    "server/src/main/java/ai/synforge/agentclient/AgentServiceClient.java",

    "server/src/main/java/ai/synforge/tools/ToolGateway.java",
    "server/src/main/java/ai/synforge/tools/ToolRegistry.java",

    "server/src/main/java/ai/synforge/sandbox/RunnerClient.java",

    "server/src/main/java/ai/synforge/evidence/CheckRunner.java",
    "server/src/main/java/ai/synforge/evidence/EvidenceCollector.java",
    "server/src/main/java/ai/synforge/evidence/PassportBuilder.java",
    "server/src/main/java/ai/synforge/evidence/Signer.java",

    "server/src/main/java/ai/synforge/review/ReviewController.java",
    "server/src/main/java/ai/synforge/review/PullRequestService.java",
    "server/src/main/java/ai/synforge/review/MergeService.java",

    "server/src/main/java/ai/synforge/controlroom/SnapshotService.java",
    "server/src/main/java/ai/synforge/controlroom/HealthService.java",

    "server/src/main/java/ai/synforge/notification/NotificationRules.java",
    "server/src/main/java/ai/synforge/notification/InApp.java",
    "server/src/main/java/ai/synforge/notification/PushSender.java",
    "server/src/main/java/ai/synforge/notification/MailSender.java",

    "server/src/main/java/ai/synforge/usage/UsageMeter.java",
    "server/src/main/java/ai/synforge/usage/BudgetService.java",

    "server/src/main/java/ai/synforge/events/OutboxRelay.java",
    "server/src/main/java/ai/synforge/events/SseHub.java",
    "server/src/main/java/ai/synforge/events/ActivityLog.java",

    "server/src/main/java/ai/synforge/jobs/JobQueue.java",
    "server/src/main/java/ai/synforge/jobs/JobWorker.java",
    "server/src/main/java/ai/synforge/jobs/LeaseReaper.java",

    "server/src/main/java/ai/synforge/audit/AuditService.java",

    "server/src/main/resources/application.yml",
    "server/src/main/resources/db/migration/V1__identity.sql",
    "server/src/main/resources/db/migration/V2__projects.sql",

    "server/src/main/resources/roles/software_engineer.yaml",
    "server/src/main/resources/roles/bug_hunter.yaml",
    "server/src/main/resources/roles/qa.yaml",
    "server/src/main/resources/roles/security.yaml",
    "server/src/main/resources/roles/devops.yaml",
    "server/src/main/resources/roles/docs.yaml",

    "server/src/main/resources/prompts/.gitkeep",
    "server/src/main/resources/rules/policy.yaml",
    "server/src/main/resources/rules/evidence.yaml",

    "agents/graphs/.gitkeep",
    "agents/roles/.gitkeep",
    "agents/tools/.gitkeep",
    "agents/llm/.gitkeep",
    "agents/tests/.gitkeep",

    "runner/src/main/java/ai/synforge/runner/SandboxController.java",
    "runner/src/main/java/ai/synforge/runner/ExecService.java",
    "runner/src/main/java/ai/synforge/runner/OutputLimiter.java",
    "runner/images/.gitkeep",

    "contracts/openapi.yaml",
    "contracts/events/.gitkeep",
    "contracts/llm/.gitkeep",
    "contracts/fixtures/.gitkeep",

    "e2e/playwright.config.ts",
    "e2e/sample-repos/.gitkeep",
    "e2e/ai-eval/.gitkeep",

    "infra/docker-compose.yml",
    "infra/server.Dockerfile",
    "infra/nginx.conf",

    ".github/workflows/ci.yml",
    ".github/workflows/deploy.yml",
    ".github/workflows/ai-eval.yml",

    "docs/README.md",
    "docs/ADRs.md",
    "docs/runbooks.md",

    "AGENTS.md",
    "DEVLOG.md",
    ".env.example",
    ".gitignore",
]


# Files that must NOT be created as 0-byte placeholders because empty manifests/workflows
# break GitHub Actions, Maven, npm, and Docker Compose parsing.
SKIP_EMPTY_NAMES = {"pom.xml", "package.json", "docker-compose.yml", "ci.yml", "deploy.yml", "ai-eval.yml"}


def generate_structure():
    ROOT.mkdir(parents=True, exist_ok=True)

    for directory in DIRS:
        (ROOT / directory).mkdir(parents=True, exist_ok=True)

    skipped = []
    for file in FILES:
        path = ROOT / file
        path.parent.mkdir(parents=True, exist_ok=True)

        # Do not overwrite existing files
        if path.exists():
            continue

        # Avoid creating empty build/workflow manifests that break CI
        if path.name in SKIP_EMPTY_NAMES:
            skipped.append(file)
            continue

        path.touch()

    print(f"SynForge structure generated at: {ROOT.resolve()}")
    print(f"Directories: {len(DIRS)}")
    print(f"Files: {len(FILES)}")
    if skipped:
        print(f"Skipped empty CI-sensitive manifests ({len(skipped)}): {', '.join(skipped)}")


if __name__ == "__main__":
    generate_structure()
