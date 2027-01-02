import { useState, type MouseEvent } from 'react';
import { ExternalLink } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { createIdempotencyKey, mapApiError } from '../../../shared/api/client';
import {
  Button,
  buttonClasses,
  ConfirmDialog,
  ErrorState,
  InlineError,
  Skeleton,
  StatusBadge,
} from '../../../shared/ui';
import { useActiveWorkspace } from '../../auth/hooks';
import { SampleProjectButton } from '../../projects/components/SampleProjectButton';
import { ScopeExplainer } from '../components/ScopeExplainer';
import {
  useGitHubConnection,
  useGitHubInstall,
  useRevokeGitHub,
} from '../hooks';

function isHttpsUrl(value: string): boolean {
  try {
    return new URL(value).protocol === 'https:';
  } catch {
    return false;
  }
}

export function ConnectGitHubPage() {
  const navigate = useNavigate();
  const { canManage } = useActiveWorkspace();
  const connection = useGitHubConnection();
  const isConnected = connection.data?.status === 'active';
  const install = useGitHubInstall(
    canManage && connection.isSuccess && !isConnected,
  );
  const revoke = useRevokeGitHub();
  const [revokeKey, setRevokeKey] = useState<string | null>(null);

  const useMocks = import.meta.env.VITE_USE_MOCKS === 'true';
  async function handleMockInstall(event: MouseEvent) {
    event.preventDefault();
    const { connectMockGitHub } = await import('../../../shared/api/mocks/db');
    connectMockGitHub();
    await connection.refetch();
    navigate('/projects/new');
  }

  return (
    <section className="sf-rise mx-auto grid w-full max-w-3xl gap-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 className="font-display text-[27px] leading-tight font-medium">
            {isConnected ? 'GitHub is connected' : 'Connect GitHub'}
          </h1>
          <p className="mt-2 max-w-xl text-sm text-slate-600">
            {isConnected
              ? 'You can change which repositories are shared on GitHub, or disconnect here.'
              : 'You choose the repositories on GitHub, and you can take access back at any time.'}
          </p>
        </div>
        {isConnected && <StatusBadge label="Connected" tone="success" />}
      </div>

      {connection.isPending && (
        <Skeleton label="Checking your GitHub connection" rows={2} />
      )}

      {connection.isError && !connection.data && (
        <ErrorState
          title="Could not check your GitHub connection"
          error={connection.error}
          isRetrying={connection.isFetching}
          onRetry={() => void connection.refetch()}
        />
      )}

      {isConnected && (
        <>
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4">
            <p className="font-semibold break-words">
              {connection.data?.account ?? 'GitHub account'}
            </p>
            <p className="text-sm text-slate-600">
              SynForge sees only the repositories you shared.
            </p>
          </div>
          <div className="flex flex-wrap justify-between gap-2">
            {canManage ? (
              <Button
                variant="danger"
                onClick={() => setRevokeKey(createIdempotencyKey())}
              >
                Disconnect
              </Button>
            ) : (
              <span />
            )}
            <Link to="/projects/new" className={buttonClasses()}>
              Choose a repository
            </Link>
          </div>
        </>
      )}

      {connection.isSuccess && !isConnected && (
        <>
          {connection.data.status === 'suspended' && (
            <InlineError>
              Access is suspended on GitHub. Resume the SynForge app there to
              continue.
            </InlineError>
          )}
          {connection.data.status === 'revoked' && (
            <InlineError>
              Access was removed. Connect again to use your repositories.
            </InlineError>
          )}

          {!canManage && (
            <p className="rounded-xl border border-slate-200 bg-slate-100 p-4 text-sm">
              Only a workspace owner or admin can connect GitHub. Ask one of
              them to do it.
            </p>
          )}

          {canManage && install.isPending && (
            <Skeleton label="Loading the permissions" rows={2} />
          )}
          {canManage && install.isError && (
            <ErrorState
              title="Could not load the permissions"
              error={install.error}
              isRetrying={install.isFetching}
              onRetry={() => void install.refetch()}
            />
          )}
          {canManage && install.data && (
            <>
              <ScopeExplainer permissions={install.data.permissions} />
              {isHttpsUrl(install.data.installUrl) ? (
                <a
                  href={install.data.installUrl}
                  onClick={
                    useMocks
                      ? (event) => void handleMockInstall(event)
                      : undefined
                  }
                  className={buttonClasses('primary', 'lg')}
                >
                  Choose repositories on GitHub
                  <ExternalLink className="h-4 w-4" aria-hidden="true" />
                </a>
              ) : (
                <InlineError>
                  The GitHub link is not valid. Try again later.
                </InlineError>
              )}
            </>
          )}

          <div className="grid gap-3 border-t border-slate-200 pt-5">
            <p className="text-sm text-slate-600">
              Not ready to share code? Try SynForge on a sample project, or look
              around first.
            </p>
            <div className="flex flex-wrap gap-2">
              {canManage && <SampleProjectButton />}
              <Link to="/app" className={buttonClasses('ghost')}>
                Skip for now
              </Link>
            </div>
          </div>
        </>
      )}

      <ConfirmDialog
        open={revokeKey !== null}
        title="Disconnect GitHub?"
        description="SynForge loses access to every shared repository, and running tasks that use them stop. Your projects and history are kept."
        confirmLabel="Disconnect"
        variant="danger"
        isPending={revoke.isPending}
        onCancel={() => {
          setRevokeKey(null);
          revoke.reset();
        }}
        onConfirm={() => {
          if (revokeKey) {
            revoke.mutate(revokeKey, { onSuccess: () => setRevokeKey(null) });
          }
        }}
      >
        {revoke.isError && (
          <InlineError>{mapApiError(revoke.error).message}</InlineError>
        )}
      </ConfirmDialog>
    </section>
  );
}
