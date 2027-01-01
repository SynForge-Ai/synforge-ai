import { apiRequest } from '../../shared/api/client';
import type { Schemas } from '../../shared/api/types';

export type GitHubConnection = Schemas['GitHubConnectionResponse'];
export type GitHubPermission = Schemas['GitHubPermissionSummary'];
export type Repository = Schemas['Repository'];

export function getGitHubInstall() {
  return apiRequest<Schemas['GitHubInstallResponse']>({
    method: 'GET',
    url: '/github/install',
  });
}

export function getGitHubConnection() {
  return apiRequest<GitHubConnection>({
    method: 'GET',
    url: '/github/connection',
  });
}

export function revokeGitHubConnection(idempotencyKey: string) {
  return apiRequest<void>({
    method: 'DELETE',
    url: '/github/connection',
    data: { confirm: true } satisfies Schemas['ConfirmActionRequest'],
    idempotencyKey,
  });
}

export function listRepositories(params: { q?: string; cursor?: string }) {
  return apiRequest<Schemas['RepositoryPage']>({
    method: 'GET',
    url: '/repositories',
    params,
  });
}
