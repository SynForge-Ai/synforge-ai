import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  getWorkspaceId,
  isApiClientError,
  setWorkspaceId,
} from '../../shared/api/client';
import {
  getMe,
  logout,
  requestEmailCode,
  verifyEmailCode,
  type Me,
} from './api';

export const meQueryKey = ['me'] as const;

/** Keeps the current workspace if the user still belongs to it. */
export function syncWorkspace(me: Me) {
  const current = getWorkspaceId();
  const stillMember = me.workspaces.some(({ id }) => id === current);
  if (!stillMember) setWorkspaceId(me.workspaces[0]?.id ?? null);
}

export function useMe() {
  return useQuery({
    queryKey: meQueryKey,
    queryFn: async () => {
      const me = await getMe();
      // Before any workspace query can run, because guards wait for this.
      syncWorkspace(me);
      return me;
    },
    retry: (failures, error) =>
      failures < 1 && !(isApiClientError(error) && error.status === 401),
  });
}

/** Only for components rendered inside RequireAuth and RequireWorkspace. */
export function useActiveWorkspace() {
  const { data: me } = useMe();
  const workspace =
    me?.workspaces.find(({ id }) => id === getWorkspaceId()) ??
    me?.workspaces[0];
  return {
    workspace,
    workspaceId: workspace?.id ?? '',
    canManage: workspace?.role === 'owner' || workspace?.role === 'admin',
  };
}

export function useRequestEmailCode() {
  return useMutation({ mutationFn: requestEmailCode });
}

export function useVerifyEmailCode() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: verifyEmailCode,
    // Nothing cached for a previous user may reach the next one.
    onSuccess: () => {
      setWorkspaceId(null);
      queryClient.getQueryCache().clear();
    },
  });
}

export function useLogout() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: logout,
    onSuccess: () => {
      setWorkspaceId(null);
      queryClient.getQueryCache().clear();
    },
  });
}
