import type { operations } from '../generated/schema';

type GetMeResponse =
  operations['getMe']['responses'][200]['content']['application/json'];

export const mockMeResponse: GetMeResponse = {
  user: {
    id: '01940000-0000-7000-8000-000000000001',
    email: 'ayush@synforge.local',
    name: 'Ayush Agrawal',
    avatarUrl: null,
    status: 'active',
    createdAt: '2026-12-01T00:00:00Z',
  },
  workspaces: [
    {
      id: '01940000-0000-7000-8000-000000000010',
      name: 'SynForge Local Workspace',
      role: 'owner',
      stoppedAt: null,
      createdAt: '2026-12-01T00:00:00Z',
    },
  ],
  onboarding: {
    role: 'engineer',
    teamSize: '2-5',
    mainProblem: 'Verify AI engineering changes before merging',
    completedAt: '2026-12-01T00:05:00Z',
    skippedAt: null,
  },
};