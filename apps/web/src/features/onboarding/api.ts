import { apiRequest } from '../../shared/api/client';
import type { Schemas } from '../../shared/api/types';

export type OnboardingUpdate = Schemas['OnboardingUpdateRequest'];

export function updateOnboarding(data: OnboardingUpdate) {
  return apiRequest<Schemas['OnboardingProfile']>({
    method: 'PATCH',
    url: '/onboarding',
    data,
  });
}

export function createWorkspace(name: string, idempotencyKey: string) {
  return apiRequest<Schemas['Workspace']>({
    method: 'POST',
    url: '/workspaces',
    data: { name } satisfies Schemas['CreateWorkspaceRequest'],
    idempotencyKey,
  });
}
