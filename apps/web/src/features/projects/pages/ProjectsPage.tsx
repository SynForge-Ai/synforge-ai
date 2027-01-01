import { ChevronRight, FolderGit2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import {
  Button,
  buttonClasses,
  EmptyState,
  ErrorState,
  Skeleton,
} from '../../../shared/ui';
import { useActiveWorkspace } from '../../auth/hooks';
import { HealthBadge } from '../components/HealthBadge';
import { useProjects } from '../hooks';

export function ProjectsPage() {
  const { canManage } = useActiveWorkspace();
  const projects = useProjects();
  const items = projects.data?.pages.flatMap((page) => page.items) ?? [];
  const newProject = canManage && (
    <Link to="/projects/new" className={buttonClasses()}>
      New project
    </Link>
  );

  return (
    <div className="mx-auto grid max-w-5xl gap-5">
      <div className="flex min-h-11 flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-medium">Projects</h1>
        {items.length > 0 && newProject}
      </div>

      {projects.isPending && <Skeleton label="Loading projects" />}
      {projects.isError && items.length === 0 && (
        <ErrorState
          title="Could not load your projects"
          error={projects.error}
          isRetrying={projects.isFetching}
          onRetry={() => void projects.refetch()}
        />
      )}
      {projects.isSuccess && items.length === 0 && (
        <EmptyState
          icon={<FolderGit2 className="h-5 w-5" />}
          title="No projects yet"
          description={
            canManage
              ? 'Add a repository, or start with the sample project.'
              : 'A workspace owner or admin can add the first project.'
          }
          action={newProject || undefined}
        />
      )}

      {items.length > 0 && (
        <ul className="grid gap-3">
          {items.map((project, index) => (
            <li
              key={project.id}
              className="sf-rise"
              style={{ animationDelay: `${Math.min(index, 8) * 50}ms` }}
            >
              <Link
                to={`/projects/${project.id}`}
                className="flex items-center gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:-translate-y-0.5 hover:border-slate-400 hover:shadow-md focus-visible:outline-2 focus-visible:outline-indigo-600"
              >
                <span className="min-w-0 flex-1">
                  <span className="block font-semibold break-words">
                    {project.name}
                  </span>
                  <span className="text-sm text-slate-600">
                    {project.isSample ? 'Sample project' : 'GitHub repository'}
                  </span>
                </span>
                <HealthBadge health={project.health} />
                <ChevronRight
                  className="h-5 w-5 shrink-0 text-slate-600"
                  aria-hidden="true"
                />
              </Link>
            </li>
          ))}
        </ul>
      )}

      {projects.hasNextPage && (
        <Button
          variant="secondary"
          className="justify-self-center"
          isLoading={projects.isFetchingNextPage}
          onClick={() => void projects.fetchNextPage()}
        >
          Show more
        </Button>
      )}
    </div>
  );
}
