import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import { useActiveWorkspace } from '../auth/hooks';
import {
  getGitHubConnection,
  getGitHubInstall,
  listRepositories,
  revokeGitHubConnection,
} from './api';

export function useGitHubConnection() {
  const { workspaceId } = useActiveWorkspace();
  return useQuery({
    queryKey: [workspaceId, 'github-connection'],
    queryFn: getGitHubConnection,
    // The person may have just returned from granting access on GitHub.
    staleTime: 0,
  });
}

export function useGitHubInstall(enabled: boolean) {
  const { workspaceId } = useActiveWorkspace();
  return useQuery({
    queryKey: [workspaceId, 'github-install'],
    queryFn: getGitHubInstall,
    enabled,
    // The URL carries one-time state, so do not reuse an old one.
    staleTime: 0,
    gcTime: 0,
  });
}

export function useRepositories(search: string, enabled: boolean) {
  const { workspaceId } = useActiveWorkspace();
  return useInfiniteQuery({
    queryKey: [workspaceId, 'repositories', search],
    queryFn: ({ pageParam }) =>
      listRepositories({
        q: search || undefined,
        cursor: pageParam ?? undefined,
      }),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => lastPage.nextCursor,
    enabled,
    staleTime: 0,
  });
}

export function useRevokeGitHub() {
  const queryClient = useQueryClient();
  const { workspaceId } = useActiveWorkspace();
  return useMutation({
    mutationFn: revokeGitHubConnection,
    onSuccess: async () => {
      queryClient.removeQueries({ queryKey: [workspaceId, 'repositories'] });
      // Revoking also stops runs, so everything in this workspace may have changed.
      await queryClient.invalidateQueries({ queryKey: [workspaceId] });
    },
  });
}
