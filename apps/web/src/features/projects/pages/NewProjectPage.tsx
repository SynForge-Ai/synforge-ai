import { useState } from 'react';
import { ArrowRight } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { createIdempotencyKey, mapApiError } from '../../../shared/api/client';
import {
  Button,
  buttonClasses,
  Card,
  EmptyState,
  ErrorState,
  InlineError,
  SetupSteps,
  Skeleton,
} from '../../../shared/ui';
import { useActiveWorkspace } from '../../auth/hooks';
import type { Repository } from '../../github/api';
import { RepoPicker } from '../../github/components/RepoPicker';
import { useGitHubConnection } from '../../github/hooks';
import { SampleProjectButton } from '../components/SampleProjectButton';
import { useCreateProject } from '../hooks';

function createError(error: unknown): string {
  const { code, message } = mapApiError(error);
  if (code === 'DUPLICATE') return 'This repository already has a project.';
  if (code === 'REPO_NOT_GRANTED') {
    return 'SynForge no longer has access to this repository. Share it again on GitHub.';
  }
  return message;
}

export function NewProjectPage() {
  const navigate = useNavigate();
  const { canManage } = useActiveWorkspace();
  const connection = useGitHubConnection();
  const create = useCreateProject();
  const [choice, setChoice] = useState<{
    repository: Repository;
    key: string;
  } | null>(null);

  function select(repository: Repository) {
    // A new choice is a new request, so it needs its own idempotency key.
    setChoice({ repository, key: createIdempotencyKey() });
    create.reset();
  }

  return (
    <div className="mx-auto grid max-w-3xl gap-5">
      <div className="flex min-h-11 flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-medium">New project</h1>
        <SetupSteps current="Briefing" />
      </div>

      {!canManage ? (
        <EmptyState
          title="Ask an owner to add a project"
          description="Only a workspace owner or admin can add projects."
        />
      ) : (
        <Card
          className="sf-rise"
          title="Choose a repository"
          description="SynForge reads it, runs the build and tests, and tells you what it finds."
        >
          <div className="grid gap-4">
            {connection.isPending && (
              <Skeleton label="Checking your GitHub connection" />
            )}
            {connection.isError && !connection.data && (
              <ErrorState
                title="Could not check your GitHub connection"
                error={connection.error}
                isRetrying={connection.isFetching}
                onRetry={() => void connection.refetch()}
              />
            )}
            {connection.data &&
              (connection.data.status === 'active' ? (
                <RepoPicker
                  selectedId={choice?.repository.id ?? null}
                  onSelect={select}
                  disabled={create.isPending}
                />
              ) : (
                <EmptyState
                  title="GitHub is not connected"
                  description="Connect it to choose one of your repositories, or use the sample project below."
                  action={
                    <Link to="/connect/github" className={buttonClasses()}>
                      Connect GitHub
                    </Link>
                  }
                />
              ))}
            {create.isError && (
              <InlineError>{createError(create.error)}</InlineError>
            )}
            <div className="flex flex-wrap justify-between gap-2 border-t border-slate-200 pt-4">
              <SampleProjectButton disabled={create.isPending} />
              {connection.data?.status === 'active' && (
                <Button
                  disabled={!choice}
                  isLoading={create.isPending}
                  onClick={() => {
                    if (!choice) return;
                    create.mutate(
                      {
                        data: { repositoryId: choice.repository.id },
                        key: choice.key,
                      },
                      {
                        onSuccess: ({ project }) =>
                          navigate(`/projects/${project.id}`),
                      },
                    );
                  }}
                >
                  Analyse and continue
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              )}
            </div>
          </div>
        </Card>
      )}
    </div>
  );
}
