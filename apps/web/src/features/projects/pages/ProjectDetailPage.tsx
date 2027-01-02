import { Link, useParams } from 'react-router-dom';
import { isApiClientError } from '../../../shared/api/client';
import {
  buttonClasses,
  Card,
  EmptyState,
  ErrorState,
  Skeleton,
} from '../../../shared/ui';
import { useActiveWorkspace } from '../../auth/hooks';
import { BriefingPanel } from '../components/BriefingPanel';
import { CommandsForm } from '../components/CommandsForm';
import { HealthBadge } from '../components/HealthBadge';
import { useBriefing, useProject } from '../hooks';

export function ProjectDetailPage() {
  const { id = '' } = useParams();
  const { canManage } = useActiveWorkspace();
  const detail = useProject(id);
  const briefing = useBriefing(id);

  if (detail.isPending) {
    return (
      <Skeleton label="Loading the project" className="mx-auto max-w-5xl" />
    );
  }

  if (!detail.data) {
    // Another workspace's project also answers 404, and looks exactly the same.
    return isApiClientError(detail.error) && detail.error.status === 404 ? (
      <EmptyState
        className="mx-auto max-w-3xl"
        title="Project not found"
        description="It may have been removed, or you may not have access to it."
        action={
          <Link to="/projects" className={buttonClasses()}>
            All projects
          </Link>
        }
      />
    ) : (
      <ErrorState
        className="mx-auto max-w-3xl"
        title="Could not load this project"
        error={detail.error}
        isRetrying={detail.isFetching}
        onRetry={() => void detail.refetch()}
      />
    );
  }

  const { project, repository } = detail.data;
  return (
    <div className="mx-auto grid max-w-5xl gap-5">
      <div>
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="font-display text-2xl font-medium break-words">
            {project.name}
          </h1>
          <HealthBadge health={briefing.data?.health ?? project.health} />
        </div>
        <p className="mt-1 font-mono text-[13px] break-all text-slate-600">
          {repository
            ? `${repository.fullName}, ${repository.defaultBranch}`
            : 'Sample project'}
        </p>
      </div>

      <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <BriefingPanel projectId={project.id} canManage={canManage} />
        <Card
          title="Commands"
          description="SynForge runs these to check every change."
        >
          <CommandsForm
            key={project.id}
            project={project}
            canManage={canManage}
          />
        </Card>
      </div>
    </div>
  );
}
