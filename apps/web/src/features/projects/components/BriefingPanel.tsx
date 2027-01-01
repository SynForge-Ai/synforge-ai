import { useState } from 'react';
import { createIdempotencyKey, isApiClientError, mapApiError } from '../../../shared/api/client';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  InlineError,
  Skeleton,
} from '../../../shared/ui';
import type { Briefing } from '../api';
import { isAnalyzing, useAnalyzeProject, useBriefing } from '../hooks';
import { CheckResultRow } from './CheckResultRow';
import { LimitationList } from './LimitationList';

function AnalysisProgress({ status }: { status: Briefing['status'] }) {
  return (
    <div
      role="status"
      className="sf-scan rounded-xl border border-indigo-200 bg-indigo-50 p-5"
    >
      <p className="font-semibold text-indigo-900">
        {status === 'queued' ? 'Waiting to start' : 'Reading your repository'}
      </p>
      <p className="mt-1 text-sm text-slate-600">
        SynForge is running your build and tests in an isolated sandbox. You can
        leave this page.
      </p>
    </div>
  );
}

function BriefingResult({ briefing }: { briefing: Briefing }) {
  return (
    <div className="grid gap-5">
      {briefing.status === 'failed' && (
        <InlineError>
          The analysis did not finish, so this briefing may be incomplete.
        </InlineError>
      )}
      {briefing.summary && (
        <p className="max-w-prose break-words">{briefing.summary}</p>
      )}
      <div className="grid gap-3 sm:grid-cols-2">
        <CheckResultRow name="Build" result={briefing.buildResult} />
        <CheckResultRow name="Tests" result={briefing.testResult} />
      </div>
      <section className="grid gap-2.5">
        <h3 className="font-semibold">Limitations</h3>
        <LimitationList limitations={briefing.limitations} />
      </section>
      {briefing.keyAreas.length > 0 && (
        <section className="grid gap-2.5">
          <h3 className="font-semibold">Key areas</h3>
          <ul className="divide-y divide-slate-200 rounded-xl border border-slate-200">
            {briefing.keyAreas.map(({ path, purpose }) => (
              <li key={path} className="px-4 py-3 text-sm">
                <span className="block font-mono text-[13px] break-all">
                  {path}
                </span>
                <span className="text-slate-600">{purpose}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
      <p className="text-sm text-slate-600">
        {briefing.commitSha && (
          <>
            Commit{' '}
            <span className="font-mono text-[13px]">
              {briefing.commitSha.slice(0, 7)}
            </span>
            ,{' '}
          </>
        )}
        analysed{' '}
        <time dateTime={briefing.createdAt}>
          {new Date(briefing.createdAt).toLocaleString()}
        </time>
      </p>
    </div>
  );
}

export function BriefingPanel({
  projectId,
  canManage,
}: {
  projectId: string;
  canManage: boolean;
}) {
  const briefing = useBriefing(projectId);
  const analyze = useAnalyzeProject(projectId);
  // Kept across retries of one request; replaced once the server accepts it.
  const [key, setKey] = useState(createIdempotencyKey);
  const notAnalysed =
    isApiClientError(briefing.error) && briefing.error.status === 404;
  const running = isAnalyzing(briefing.data);

  const analyzeButton = canManage && (
    <Button
      variant="secondary"
      size="sm"
      disabled={running}
      isLoading={analyze.isPending}
      onClick={() =>
        analyze.mutate(key, { onSuccess: () => setKey(createIdempotencyKey()) })
      }
    >
      {notAnalysed ? 'Analyse now' : 'Analyse again'}
    </Button>
  );

  return (
    <Card
      title="Project briefing"
      description="What SynForge found by running the project itself."
      action={notAnalysed ? undefined : analyzeButton}
    >
      <div className="grid gap-4">
        {analyze.isError && (
          <InlineError>{mapApiError(analyze.error).message}</InlineError>
        )}
        {briefing.isPending && <Skeleton label="Loading the briefing" />}
        {notAnalysed && (
          <EmptyState
            title="Not analysed yet"
            description="Run an analysis to see whether the project builds and what may limit the work."
            action={analyzeButton || undefined}
          />
        )}
        {briefing.isError && !notAnalysed && (
          <ErrorState
            title={
              briefing.data
                ? 'Could not refresh the briefing'
                : 'Could not load the briefing'
            }
            error={briefing.error}
            isRetrying={briefing.isFetching}
            onRetry={() => void briefing.refetch()}
          />
        )}
        {briefing.data && !notAnalysed &&
          (running ? (
            <AnalysisProgress status={briefing.data.status} />
          ) : (
            <BriefingResult briefing={briefing.data} />
          ))}
      </div>
    </Card>
  );
}
