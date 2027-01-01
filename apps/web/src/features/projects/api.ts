import { apiRequest } from '../../shared/api/client';
import type { Schemas } from '../../shared/api/types';

export type Project = Schemas['Project'];
export type ProjectHealth = Schemas['ProjectHealth'];
export type Briefing = Schemas['ProjectBriefingResponse'];
export type CheckResult = Schemas['AnalysisCheckResult'];
export type CreateProject = Schemas['CreateProjectRequest'];
export type UpdateProject = Schemas['UpdateProjectRequest'];

const path = (id: string) => `/projects/${encodeURIComponent(id)}`;

export function listProjects(cursor: string | null) {
  return apiRequest<Schemas['ProjectPage']>({
    method: 'GET',
    url: '/projects',
    params: { cursor: cursor ?? undefined },
  });
}

export function getProject(id: string) {
  return apiRequest<Schemas['ProjectDetail']>({ method: 'GET', url: path(id) });
}

export function createProject(data: CreateProject, idempotencyKey: string) {
  return apiRequest<Schemas['ProjectCreatedResponse']>({
    method: 'POST',
    url: '/projects',
    data,
    idempotencyKey,
  });
}

export function updateProject(id: string, data: UpdateProject) {
  return apiRequest<Project>({ method: 'PATCH', url: path(id), data });
}

export function analyzeProject(id: string, idempotencyKey: string) {
  return apiRequest<Schemas['AnalysisAcceptedResponse']>({
    method: 'POST',
    url: `${path(id)}/analyze`,
    idempotencyKey,
  });
}

export function getBriefing(id: string) {
  return apiRequest<Briefing>({ method: 'GET', url: `${path(id)}/briefing` });
}
