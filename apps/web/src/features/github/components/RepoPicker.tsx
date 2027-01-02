import { useEffect, useState } from 'react';
import { Lock, Search } from 'lucide-react';
import {
  Button,
  EmptyState,
  ErrorState,
  Skeleton,
} from '../../../shared/ui';
import type { Repository } from '../api';
import { useRepositories } from '../hooks';

function useDebounced(value: string, delay: number) {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delay);
    return () => window.clearTimeout(timer);
  }, [value, delay]);
  return debounced;
}

export interface RepoPickerProps {
  selectedId: string | null;
  onSelect: (repository: Repository) => void;
  disabled?: boolean;
}

export function RepoPicker({
  selectedId,
  onSelect,
  disabled = false,
}: RepoPickerProps) {
  const [search, setSearch] = useState('');
  const query = useDebounced(search.trim(), 250);
  const repositories = useRepositories(query, true);
  const items = repositories.data?.pages.flatMap((page) => page.items) ?? [];

  return (
    <div className="grid gap-3">
      <div className="relative">
        <label htmlFor="repo-search" className="sr-only">
          Search repositories
        </label>
        <Search
          className="pointer-events-none absolute top-1/2 left-3.5 h-4.5 w-4.5 -translate-y-1/2 text-slate-600"
          aria-hidden="true"
        />
        <input
          id="repo-search"
          type="search"
          value={search}
          maxLength={200}
          placeholder="Search repositories"
          onChange={(event) => setSearch(event.target.value)}
          className="min-h-11 w-full rounded-xl border border-slate-300 bg-slate-100 pr-3.5 pl-10 text-base placeholder:text-slate-600 focus-visible:outline-2 focus-visible:outline-indigo-600"
        />
      </div>

      {repositories.isPending && <Skeleton label="Loading repositories" />}

      {repositories.isError && items.length === 0 && (
        <ErrorState
          title="Could not load your repositories"
          error={repositories.error}
          isRetrying={repositories.isFetching}
          onRetry={() => void repositories.refetch()}
        />
      )}

      {repositories.isSuccess && items.length === 0 && (
        <EmptyState
          title={query ? 'No repository matches' : 'No repositories shared yet'}
          description={
            query
              ? 'Try another name. Only repositories you shared with SynForge appear here.'
              : 'On GitHub, choose at least one repository for the SynForge app.'
          }
        />
      )}

      {items.length > 0 && (
        <fieldset disabled={disabled} className="grid gap-2">
          <legend className="sr-only">Choose a repository</legend>
          {items.map((repository, index) => {
            const revoked = repository.accessStatus === 'revoked';
            return (
              <label
                key={repository.id}
                className="sf-slide flex min-h-16 cursor-pointer items-center gap-3.5 rounded-xl border border-slate-200 px-4 py-3 transition-colors hover:border-slate-400 has-checked:border-slate-700 has-checked:bg-slate-100 has-disabled:cursor-not-allowed has-disabled:opacity-60"
                style={{ animationDelay: `${Math.min(index, 8) * 40}ms` }}
              >
                <input
                  type="radio"
                  name="repository"
                  checked={repository.id === selectedId}
                  disabled={revoked}
                  onChange={() => onSelect(repository)}
                  className="h-4.5 w-4.5 shrink-0 accent-zinc-950"
                />
                <span className="min-w-0 flex-1">
                  <span className="block font-semibold break-words">
                    {repository.fullName}
                  </span>
                  <span className="block font-mono text-xs break-all text-slate-600">
                    {repository.defaultBranch}
                  </span>
                </span>
                {revoked ? (
                  <span className="text-[13px] text-red-800">
                    Access removed
                  </span>
                ) : (
                  repository.isPrivate && (
                    <span className="inline-flex items-center gap-1.5 text-[13px] text-slate-600">
                      <Lock className="h-3.5 w-3.5" aria-hidden="true" />
                      Private
                    </span>
                  )
                )}
              </label>
            );
          })}
        </fieldset>
      )}

      {repositories.hasNextPage && (
        <Button
          variant="secondary"
          className="justify-self-center"
          isLoading={repositories.isFetchingNextPage}
          onClick={() => void repositories.fetchNextPage()}
        >
          Show more
        </Button>
      )}
    </div>
  );
}
