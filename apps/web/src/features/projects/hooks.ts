import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import { isApiClientError } from '../../shared/api/client';
import { useActiveWorkspace } from '../auth/hooks';
import {
  analyzeProject,
  createProject,
  getBriefing,
  getProject,
  listProjects,
  updateProject,
  type Briefing,
  type CreateProject,
  type UpdateProject,
} from './api';

const POLL_MS = 2000;

export function isAnalyzing(briefing: Briefing | undefined): boolean {
  return briefing?.status === 'queued' || briefing?.status === 'running';
}

function isNotFound(error: unknown) {
  return isApiClientError(error) && error.status === 404;
}

export function useProjects() {
  const { workspaceId } = useActiveWorkspace();
  return useInfiniteQuery({
    queryKey: [workspaceId, 'projects'],
    queryFn: ({ pageParam }) => listProjects(pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => lastPage.nextCursor,
  });
}

export function useProject(id: string) {
  const { workspaceId } = useActiveWorkspace();
  return useQuery({
    queryKey: [workspaceId, 'project', id],
    queryFn: () => getProject(id),
    retry: (failures, error) => failures < 1 && !isNotFound(error),
  });
}

export function useBriefing(id: string) {
  const { workspaceId } = useActiveWorkspace();
  return useQuery({
    queryKey: [workspaceId, 'briefing', id],
    queryFn: () => getBriefing(id),
    retry: (failures, error) => failures < 1 && !isNotFound(error),
    // Live workspace events arrive in Phase 3; until then, poll while it runs.
    refetchInterval: (query) =>
      isAnalyzing(query.state.data) ? POLL_MS : false,
  });
}

export function useCreateProject() {
  const queryClient = useQueryClient();
  const { workspaceId } = useActiveWorkspace();
  return useMutation({
    mutationFn: ({ data, key }: { data: CreateProject; key: string }) =>
      createProject(data, key),
    onSuccess: () =>
      queryClient.invalidateQueries({ queryKey: [workspaceId, 'projects'] }),
  });
}

export function useUpdateProject(id: string) {
  const queryClient = useQueryClient();
  const { workspaceId } = useActiveWorkspace();
  return useMutation({
    mutationFn: (data: UpdateProject) => updateProject(id, data),
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: [workspaceId, 'project', id] }),
        queryClient.invalidateQueries({ queryKey: [workspaceId, 'projects'] }),
      ]),
  });
}

export function useAnalyzeProject(id: string) {
  const queryClient = useQueryClient();
  const { workspaceId } = useActiveWorkspace();
  return useMutation({
    mutationFn: (key: string) => analyzeProject(id, key),
    onSettled: () =>
      queryClient.invalidateQueries({ queryKey: [workspaceId, 'briefing', id] }),
  });
}
