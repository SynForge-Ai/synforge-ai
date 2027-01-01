import { http, HttpResponse } from 'msw';
import type { Schemas } from '../types';
import {
  analysisOutcome,
  MOCK_CODE,
  mockDb,
  mockId,
  mockRepositories,
  saveMockSession,
  type MockProject,
} from './db';

const api = (path: string) => `*/api/v1${path}`;

export function mockError(
  status: number,
  code: Schemas['ErrorCode'],
  message: string,
) {
  return HttpResponse.json(
    {
      error: { code, message, details: [], requestId: 'mock-request' },
    } satisfies Schemas['ErrorResponse'],
    { status },
  );
}

const unauthenticated = () =>
  mockError(401, 'UNAUTHENTICATED', 'Sign in to continue.');
const notFound = () => mockError(404, 'NOT_FOUND', 'Not found.');

function findProject(id: string | readonly string[] | undefined) {
  return mockDb.projects.find(({ project }) => project.id === id);
}

/** Moves a mock analysis forward by the time since it started. */
function settleAnalysis(item: MockProject) {
  const { briefing } = item;
  if (!briefing || (briefing.status !== 'queued' && briefing.status !== 'running')) {
    return;
  }
  const elapsed = Date.now() - item.analysisStartedAt;
  if (elapsed < mockDb.analysisMs) {
    briefing.status = elapsed < mockDb.analysisMs / 4 ? 'queued' : 'running';
    return;
  }
  Object.assign(briefing, analysisOutcome(item), {
    status: 'done',
    commitSha: 'a1b2c3d4e5f6',
  });
  item.project.health = briefing.health;
  saveMockSession();
}

function startAnalysis(item: MockProject): string {
  const analysisId = mockId();
  item.analysisStartedAt = Date.now();
  item.briefing = {
    analysisId,
    status: 'queued',
    health: 'unknown',
    buildResult: null,
    testResult: null,
    summary: null,
    keyAreas: [],
    limitations: [],
    commitSha: null,
    createdAt: new Date().toISOString(),
  };
  return analysisId;
}

export const handlers = [
  // Returning nothing lets the matching handler below answer.
  http.all(api('/*'), ({ request }) => {
    const isPublic = new URL(request.url).pathname.includes('/api/v1/auth/email/');
    return mockDb.signedIn || isPublic ? undefined : unauthenticated();
  }),

  http.get(api('/me'), () => HttpResponse.json(mockDb.me)),

  http.post(api('/auth/email/request'), () =>
    HttpResponse.json(
      { status: 'accepted', message: null } satisfies Schemas['StatusMessage'],
      { status: 202 },
    ),
  ),

  http.post(api('/auth/email/verify'), async ({ request }) => {
    const body = (await request.json()) as Schemas['EmailCodeVerifyRequest'];
    if (body.code !== MOCK_CODE) {
      return mockError(401, 'UNAUTHENTICATED', 'Invalid or expired code.');
    }
    mockDb.signedIn = true;
    saveMockSession();
    return HttpResponse.json({
      user: mockDb.me.user,
    } satisfies Schemas['AuthUserResponse']);
  }),

  http.post(api('/auth/logout'), () => {
    mockDb.signedIn = false;
    saveMockSession();
    return new HttpResponse(null, { status: 204 });
  }),

  http.patch(api('/onboarding'), async ({ request }) => {
    const body = (await request.json()) as Schemas['OnboardingUpdateRequest'];
    const now = new Date().toISOString();
    mockDb.me.onboarding = {
      role: body.role ?? null,
      teamSize: body.teamSize ?? null,
      mainProblem: body.mainProblem ?? null,
      completedAt: body.skip ? null : now,
      skippedAt: body.skip ? now : null,
    };
    saveMockSession();
    return HttpResponse.json(mockDb.me.onboarding);
  }),

  http.post(api('/workspaces'), async ({ request }) => {
    const body = (await request.json()) as Schemas['CreateWorkspaceRequest'];
    const workspace: Schemas['Workspace'] = {
      id: mockId(),
      name: body.name,
      role: 'owner',
      stoppedAt: null,
      createdAt: new Date().toISOString(),
    };
    mockDb.me.workspaces.push(workspace);
    saveMockSession();
    return HttpResponse.json(workspace, { status: 201 });
  }),

  http.get(api('/github/install'), () =>
    HttpResponse.json({
      permissions: [
        { permission: 'Metadata', level: 'read', reason: 'Required by GitHub.' },
        {
          permission: 'Contents',
          level: 'write',
          reason: 'Clone the code and push task branches.',
        },
        {
          permission: 'Pull requests',
          level: 'write',
          reason: 'Open and track pull requests.',
        },
        {
          permission: 'Checks and commit statuses',
          level: 'read',
          reason: 'Show your CI results.',
        },
        {
          permission: 'Actions',
          level: 'read',
          reason: 'Read CI logs for the DevOps Engineer.',
        },
      ],
      installUrl: 'https://github.com/apps/synforge-local/installations/new',
    } satisfies Schemas['GitHubInstallResponse']),
  ),

  http.get(api('/github/connection'), () =>
    HttpResponse.json(mockDb.connection),
  ),

  http.delete(api('/github/connection'), () => {
    mockDb.connection = { ...mockDb.connection, status: 'revoked' };
    saveMockSession();
    return new HttpResponse(null, { status: 204 });
  }),

  http.get(api('/repositories'), ({ request }) => {
    const q = new URL(request.url).searchParams.get('q')?.toLowerCase() ?? '';
    return HttpResponse.json({
      items: mockRepositories.filter(({ fullName }) =>
        fullName.toLowerCase().includes(q),
      ),
      nextCursor: null,
    } satisfies Schemas['RepositoryPage']);
  }),

  http.get(api('/projects'), () => {
    mockDb.projects.forEach(settleAnalysis);
    return HttpResponse.json({
      items: mockDb.projects.map(({ project }) => project),
      nextCursor: null,
    } satisfies Schemas['ProjectPage']);
  }),

  http.post(api('/projects'), async ({ request }) => {
    const body = (await request.json()) as Schemas['CreateProjectRequest'];
    const repository =
      'repositoryId' in body
        ? mockRepositories.find(({ id }) => id === body.repositoryId)
        : null;
    if (repository === undefined || repository?.accessStatus === 'revoked') {
      return mockError(422, 'REPO_NOT_GRANTED', 'Repository is not granted.');
    }
    if (
      repository &&
      mockDb.projects.some(({ project }) => project.repositoryId === repository.id)
    ) {
      return mockError(409, 'DUPLICATE', 'A project already exists.');
    }
    const item: MockProject = {
      project: {
        id: mockId(),
        repositoryId: repository?.id ?? null,
        name: repository?.fullName.split('/')[1] ?? 'Sample Java Service',
        isSample: !repository,
        health: 'unknown',
        commands: { build: 'mvn -B package -DskipTests', test: 'mvn -B test' },
        prEnabled: true,
        createdAt: new Date().toISOString(),
      },
      repository: repository ?? null,
      briefing: null,
      analysisStartedAt: 0,
    };
    const analysisId = startAnalysis(item);
    mockDb.projects.push(item);
    saveMockSession();
    return HttpResponse.json(
      {
        project: item.project,
        analysisId,
      } satisfies Schemas['ProjectCreatedResponse'],
      { status: 201 },
    );
  }),

  http.get(api('/projects/:id'), ({ params }) => {
    const item = findProject(params.id);
    if (!item) return notFound();
    settleAnalysis(item);
    return HttpResponse.json({
      project: item.project,
      repository: item.repository,
      permissions: [],
      rules: [],
    } satisfies Schemas['ProjectDetail']);
  }),

  http.patch(api('/projects/:id'), async ({ params, request }) => {
    const item = findProject(params.id);
    if (!item) return notFound();
    const body = (await request.json()) as Schemas['UpdateProjectRequest'];
    Object.assign(item.project, body);
    saveMockSession();
    return HttpResponse.json(item.project);
  }),

  http.post(api('/projects/:id/analyze'), ({ params }) => {
    const item = findProject(params.id);
    if (!item) return notFound();
    const analysisId = startAnalysis(item);
    saveMockSession();
    return HttpResponse.json(
      { analysisId } satisfies Schemas['AnalysisAcceptedResponse'],
      { status: 202 },
    );
  }),

  http.get(api('/projects/:id/briefing'), ({ params }) => {
    const item = findProject(params.id);
    if (!item?.briefing) return notFound();
    settleAnalysis(item);
    return HttpResponse.json(item.briefing);
  }),
];
