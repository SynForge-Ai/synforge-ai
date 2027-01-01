/**
 * LOCAL MOCK ONLY. An in-memory stand-in for the platform API (D-14, MSW), used
 * with VITE_USE_MOCKS=true and in tests. Response types come from the contract.
 */
import type { Schemas } from '../types';
import { mockMeResponse } from './me.fixture';

export type MockProject = {
  project: Schemas['Project'];
  repository: Schemas['Repository'] | null;
  /** null means the project was never analysed. */
  briefing: Schemas['ProjectBriefingResponse'] | null;
  analysisStartedAt: number;
};

export interface MockDb {
  signedIn: boolean;
  me: Schemas['MeResponse'];
  connection: Schemas['GitHubConnectionResponse'];
  projects: MockProject[];
  /** How long a mock analysis stays queued, then running. */
  analysisMs: number;
  nextId: number;
}

export const MOCK_CODE = '123456';
const STORAGE_KEY = 'synforge.mock-db';

const notConnected: MockDb['connection'] = {
  status: 'not_connected',
  account: null,
  installationId: null,
  connectedAt: null,
};

export const mockConnection: MockDb['connection'] = {
  status: 'active',
  account: 'acme-platform',
  installationId: 1001,
  connectedAt: '2026-12-28T09:00:00Z',
};

function repository(
  index: number,
  fullName: string,
  extra: Partial<Schemas['Repository']> = {},
): Schemas['Repository'] {
  return {
    id: `01940000-0000-7000-8000-00000000010${index}`,
    githubRepoId: 5000 + index,
    fullName,
    defaultBranch: 'main',
    isPrivate: true,
    accessStatus: 'granted',
    ...extra,
  };
}

export const mockRepositories = [
  repository(1, 'acme-platform/api-gateway'),
  repository(2, 'acme-platform/web-client', { isPrivate: false }),
  repository(3, 'acme-platform/broken-build'),
  repository(4, 'acme-platform/legacy-etl', { defaultBranch: 'master' }),
  repository(5, 'acme-platform/archived-tools', { accessStatus: 'revoked' }),
];

type Outcome = Pick<
  Schemas['ProjectBriefingResponse'],
  | 'health'
  | 'buildResult'
  | 'testResult'
  | 'summary'
  | 'keyAreas'
  | 'limitations'
>;

const healthyOutcome: Outcome = {
  health: 'ready',
  buildResult: 'passed',
  testResult: 'passed',
  summary: 'A Spring Boot service that routes requests and manages sessions.',
  keyAreas: [
    { path: 'pom.xml', purpose: 'Maven build definition' },
    { path: 'src/main/java/example/SessionService.java', purpose: 'Sessions' },
  ],
  limitations: [],
};

/** Keyed by repository name; anything else gets the healthy outcome. */
const outcomes: Record<string, Outcome> = {
  'acme-platform/broken-build': {
    health: 'limited',
    buildResult: 'failed',
    testResult: 'not_run',
    summary: 'A Maven service. The build stops with a compile error.',
    keyAreas: [{ path: 'pom.xml', purpose: 'Maven build definition' }],
    limitations: [
      'The build failed, so tests did not run',
      'Work on this project cannot be proven until it builds',
    ],
  },
  'acme-platform/legacy-etl': {
    health: 'blocked',
    buildResult: 'not_run',
    testResult: 'not_run',
    summary: null,
    keyAreas: [],
    limitations: ['Scala and SBT are not supported yet'],
  },
  sample: {
    ...healthyOutcome,
    summary: 'A small demo service for user registration.',
    limitations: ['Contains one known bug, used by the demo task'],
  },
};

function createDb(): MockDb {
  return {
    signedIn: true,
    me: structuredClone(mockMeResponse),
    connection: { ...notConnected },
    projects: [],
    analysisMs: 0,
    nextId: 1,
  };
}

export let mockDb = createDb();

/** Tests start signed in and onboarded, with nothing connected. */
export function resetMockDb(overrides: Partial<MockDb> = {}) {
  mockDb = { ...createDb(), ...overrides };
}

export function mockId(): string {
  const id = String(mockDb.nextId).padStart(12, '0');
  mockDb.nextId += 1;
  return `01940000-0000-7000-9000-${id}`;
}

export function analysisOutcome(item: MockProject): Outcome {
  return (
    outcomes[item.project.isSample ? 'sample' : (item.repository?.fullName ?? '')] ??
    healthyOutcome
  );
}

/** Browser only: a new visitor, kept across reloads until the tab closes. */
export function startMockSession() {
  try {
    const saved = sessionStorage.getItem(STORAGE_KEY);
    if (saved) {
      mockDb = JSON.parse(saved) as MockDb;
      return;
    }
  } catch {
    // Storage can be blocked; the mock then starts fresh on every load.
  }
  resetMockDb({ signedIn: false, analysisMs: 4000 });
  mockDb.me.onboarding = {
    role: null,
    teamSize: null,
    mainProblem: null,
    completedAt: null,
    skippedAt: null,
  };
}

export function saveMockSession() {
  if (mockDb.analysisMs === 0) return; // tests
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(mockDb));
  } catch {
    // See startMockSession.
  }
}

export function signInMockUser() {
  mockDb.signedIn = true;
  saveMockSession();
}

export function connectMockGitHub() {
  mockDb.connection = { ...mockConnection };
  saveMockSession();
}
