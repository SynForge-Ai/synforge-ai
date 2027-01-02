import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useMe } from '../features/auth/hooks';
import { CreateWorkspacePage } from '../features/onboarding/pages/CreateWorkspacePage';
import { isApiClientError } from '../shared/api/client';
import { withNext } from '../shared/lib/safeNext';
import { ErrorState, Skeleton } from '../shared/ui';

function useCurrentPath() {
  const { pathname, search, hash } = useLocation();
  return `${pathname}${search}${hash}`;
}

/** Guards only steer the screen. The server enforces every permission. */
export function RequireAuth() {
  const me = useMe();
  const here = useCurrentPath();

  // Checked before data: after a session ends, the old data is still cached.
  if (isApiClientError(me.error) && me.error.status === 401) {
    return <Navigate to={withNext('/signin', here)} replace />;
  }
  if (me.data) return <Outlet />;

  return (
    <div className="mx-auto w-full max-w-xl px-4 py-16">
      {me.isError ? (
        <ErrorState
          title="Could not open your workspace"
          error={me.error}
          isRetrying={me.isFetching}
          onRetry={() => void me.refetch()}
        />
      ) : (
        <Skeleton label="Opening your workspace" />
      )}
    </div>
  );
}

export function RequireOnboarding() {
  const { data: me } = useMe();
  const here = useCurrentPath();
  const isFinished = me?.onboarding.completedAt || me?.onboarding.skippedAt;
  return isFinished ? (
    <Outlet />
  ) : (
    <Navigate to={withNext('/onboarding', here)} replace />
  );
}

export function RequireWorkspace() {
  const { data: me } = useMe();
  if (me?.workspaces.length) return <Outlet />;
  return (
    <div className="px-4 py-10">
      <CreateWorkspacePage />
    </div>
  );
}
