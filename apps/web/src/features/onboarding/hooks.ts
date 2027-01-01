import { useMutation, useQueryClient } from '@tanstack/react-query';
import { setWorkspaceId } from '../../shared/api/client';
import type { Me } from '../auth/api';
import { meQueryKey } from '../auth/hooks';
import { createWorkspace, updateOnboarding } from './api';

export function useUpdateOnboarding() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: updateOnboarding,
    onSuccess: (onboarding) => {
      queryClient.setQueryData<Me>(meQueryKey, (me) =>
        me ? { ...me, onboarding } : me,
      );
    },
  });
}

export function useCreateWorkspace() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ name, key }: { name: string; key: string }) =>
      createWorkspace(name, key),
    onSuccess: (workspace) => {
      setWorkspaceId(workspace.id);
      queryClient.setQueryData<Me>(meQueryKey, (me) =>
        me ? { ...me, workspaces: [...me.workspaces, workspace] } : me,
      );
    },
  });
}
