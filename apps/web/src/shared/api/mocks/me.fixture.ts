// TEMPORARY LOCAL MOCK (A0-03): matches §11.2 GET /me summary ({user, workspaces, onboarding}).
// Replace with generated types from contracts/openapi.yaml once K0-03 merges.
export const mockMeResponse = {
  user: {
    id: '01940000-0000-7000-8000-000000000001',
    email: 'ayush@synforge.local',
    name: 'Ayush Agrawal',
    avatarUrl: null,
    status: 'active',
  },
  workspaces: [
    {
      id: '01940000-0000-7000-8000-000000000010',
      name: 'SynForge Local Workspace',
      role: 'owner',
    },
  ],
  onboarding: {
    role: 'engineer',
    teamSize: '2-5',
    mainProblem: 'Verify AI engineering changes before merging',
    completedAt: null,
    skippedAt: null,
  },
};