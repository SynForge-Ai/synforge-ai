
from pathlib import Path

ROOT = Path(".")

# Directory -> files
TREE = {
    # Frontend
    "apps/web/public": [],
    "apps/web/src/app": [
        "main.tsx",
        "router.tsx",
        "guards.tsx",
        "providers.tsx",
    ],
    "apps/web/src/layouts": [],
    
    # Feature modules
    **{
        f"apps/web/src/features/{feature}": [
            "api.ts",
            "hooks.ts",
            "pages/index.tsx",
            "components/index.tsx",
        ]
        for feature in [
            "marketing", "auth", "onboarding", "github",
            "projects", "dashboard", "employees", "firstday",
            "tasks", "contracts", "timeline", "collaboration",
            "controlroom", "passport", "review", "notifications",
            "knowledge", "settings",
        ]
    },

    # Shared frontend
    "apps/web/src/shared/ui": [
        "Button.tsx",
        "Card.tsx",
        "ConfirmDialog.tsx",
        "StatusBadge.tsx",
        "EmptyState.tsx",
    ],
    "apps/web/src/shared/api": ["client.ts"],
    "apps/web/src/shared/api/generated": [],
    "apps/web/src/shared/realtime": ["eventStream.ts"],
    "apps/web/src": ["sw.ts"],
    "apps/web": ["package.json", "vite.config.ts"],

    # Java backend
    "server/src/main/java/ai/synforge": [
        "SynForgeApplication.java",
    ],
    "server/src/main/java/ai/synforge/common": [
        "ApiError.java",
        "ErrorHandler.java",
        "Idempotency.java",
        "Paging.java",
        "Ids.java",
    ],
    "server/src/main/java/ai/synforge/security": [
        "SecurityConfig.java",
        "SessionFilter.java",
        "PolicyEngine.java",
        "RateLimiter.java",
    ],
    "server/src/main/java/ai/synforge/identity": [
        "AuthController.java",
        "OAuthService.java",
        "EmailCodeService.java",
        "WorkspaceService.java",
    ],
    "server/src/main/java/ai/synforge/github": [
        "GitHubAppAuth.java",
        "GitHubClient.java",
        "WebhookController.java",
        "GitService.java",
    ],
    "server/src/main/java/ai/synforge/project": [
        "ProjectController.java",
        "AnalysisJobHandler.java",
        "BriefingService.java",
        "KnowledgeService.java",
    ],
    "server/src/main/java/ai/synforge/employee": [
        "EmployeeController.java",
        "RoleCatalog.java",
        "PermissionService.java",
        "FirstDayService.java",
    ],
    "server/src/main/java/ai/synforge/task": [
        "TaskController.java",
        "TaskService.java",
        "TaskStateMachine.java",
    ],
    "server/src/main/java/ai/synforge/contract": [
        "ContractController.java",
        "ContractGenerator.java",
        "ApprovalService.java",
        "CostEstimator.java",
    ],
    "server/src/main/java/ai/synforge/orchestration": [
        "Orchestrator.java",
        "Coordinator.java",
        "HandoffService.java",
        "RunJobHandler.java",
    ],
    "server/src/main/java/ai/synforge/agentclient": [
        "AgentServiceClient.java",
        "AgentInternalController.java",
        "BudgetService.java",
        "ToolAccessService.java",
    ],
    "server/src/main/java/ai/synforge/tools": [
        "ToolGateway.java",
        "ToolRegistry.java",
    ],
    "server/src/main/java/ai/synforge/sandbox": [
        "RunnerClient.java",
    ],
    "server/src/main/java/ai/synforge/evidence": [
        "CheckRunner.java",
        "EvidenceCollector.java",
        "PassportBuilder.java",
        "Signer.java",
    ],
    "server/src/main/java/ai/synforge/review": [
        "ReviewController.java",
        "PullRequestService.java",
        "MergeService.java",
    ],
    "server/src/main/java/ai/synforge/controlroom": [
        "SnapshotService.java",
        "HealthService.java",
    ],
    "server/src/main/java/ai/synforge/notification": [
        "NotificationRules.java",
        "InApp.java",
        "PushSender.java",
        "MailSender.java",
    ],
    "server/src/main/java/ai/synforge/usage": [
        "UsageMeter.java",
        "BudgetService.java",
    ],
    "server/src/main/java/ai/synforge/events": [
        "OutboxRelay.java",
        "SseHub.java",
        "ActivityLog.java",
    ],
    "server/src/main/java/ai/synforge/jobs": [
        "JobQueue.java",
        "JobWorker.java",
        "LeaseReaper.java",
    ],
    "server/src/main/java/ai/synforge/audit": [
        "AuditService.java",
    ],

    # Backend resources
    "server/src/main/resources": ["application.yml"],
    "server/src/main/resources/db/migration": [
        "V1__identity.sql",
        "V2__projects.sql",
    ],
    "server/src/main/resources/roles": [
        "software_engineer.yaml",
        "bug_hunter.yaml",
        "qa.yaml",
        "security.yaml",
        "devops.yaml",
        "docs.yaml",
    ],
    "server/src/main/resources/prompts": [
        "system_prompt_v1.txt",
    ],
    "server/src/main/resources/rules": [
        "policy.yaml",
        "evidence.yaml",
    ],
    "server/src/test": [],

    # Python agent system
    "agents/graphs": [],
    "agents/roles": [],
    "agents/tools": [],
    "agents/llm": [],
    "agents/tests": [],

    # Sandbox runner
    "runner": [
        "SandboxController.java",
        "ExecService.java",
        "OutputLimiter.java",
    ],
    "runner/images": [],

    # API, events, LLM contracts and fixtures
    "contracts": ["openapi.yaml"],
    "contracts/events": [],
    "contracts/llm": [],
    "contracts/fixtures": [],

    # End-to-end testing
    "e2e": [],
    "e2e/sample-repos": [],
    "e2e/ai-eval": [],

    # Infrastructure and CI/CD
    "infra": [
        "docker-compose.yml",
        "server.Dockerfile",
        "nginx.conf",
    ],
    ".github/workflows": [
        "ci.yml",
        "deploy.yml",
        "ai-eval.yml",
    ],

    # Documentation
    "docs": [],
}

ROOT_FILES = [
    "AGENTS.md",
    "DEVLOG.md",
    ".env.example",
    ".gitignore",
    "server/pom.xml",
]


def create_project():
    created_dirs = 0
    created_files = 0

    for folder, files in TREE.items():
        path = ROOT / folder

        if not path.exists():
            path.mkdir(parents=True, exist_ok=True)
            created_dirs += 1
        else:
            path.mkdir(parents=True, exist_ok=True)

        for filename in files:
            file_path = path / filename

            # Support nested filenames such as pages/index.tsx
            file_path.parent.mkdir(parents=True, exist_ok=True)

            # Never overwrite existing files
            if not file_path.exists():
                file_path.touch()
                created_files += 1

    for filename in ROOT_FILES:
        file_path = ROOT / filename
        file_path.parent.mkdir(parents=True, exist_ok=True)

        if not file_path.exists():
            file_path.touch()
            created_files += 1

    print(f"SynForge created at: {ROOT.resolve()}")
    print(f"New directories: {created_dirs}")
    print(f"New files: {created_files}")
    print("Existing files were preserved.")


if __name__ == "__main__":
    create_project()
