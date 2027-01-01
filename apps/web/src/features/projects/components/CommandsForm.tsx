import { useState, type FormEvent } from 'react';
import { mapApiError } from '../../../shared/api/client';
import { Button, InlineError } from '../../../shared/ui';
import type { Project } from '../api';
import { useUpdateProject } from '../hooks';

const fields = [
  { key: 'build', label: 'Build command' },
  { key: 'test', label: 'Test command' },
] as const;

export function CommandsForm({
  project,
  canManage,
}: {
  project: Project;
  canManage: boolean;
}) {
  const [draft, setDraft] = useState({
    build: project.commands.build ?? '',
    test: project.commands.test ?? '',
  });
  const update = useUpdateProject(project.id);
  const isChanged = fields.some(
    ({ key }) => draft[key].trim() !== (project.commands[key] ?? ''),
  );

  function submit(event: FormEvent) {
    event.preventDefault();
    update.mutate({
      commands: {
        build: draft.build.trim() || null,
        test: draft.test.trim() || null,
      },
    });
  }

  return (
    <form onSubmit={submit} className="grid gap-3">
      {fields.map(({ key, label }) => (
        <div key={key} className="grid gap-1.5">
          <label htmlFor={`command-${key}`} className="text-sm">
            {label}
          </label>
          <input
            id={`command-${key}`}
            value={draft[key]}
            maxLength={500}
            readOnly={!canManage}
            spellCheck={false}
            autoComplete="off"
            placeholder="Not set"
            onChange={(event) =>
              setDraft({ ...draft, [key]: event.target.value })
            }
            className="min-h-11 w-full rounded-xl border border-slate-300 bg-slate-100 px-3.5 font-mono text-base placeholder:text-slate-600 focus-visible:outline-2 focus-visible:outline-indigo-600 sm:text-sm"
          />
        </div>
      ))}
      {update.isError && (
        <InlineError>{mapApiError(update.error).message}</InlineError>
      )}
      {canManage && (
        <div className="flex flex-wrap items-center gap-3">
          <Button
            type="submit"
            variant="secondary"
            disabled={!isChanged}
            isLoading={update.isPending}
          >
            Save commands
          </Button>
          <p role="status" className="text-sm text-slate-600">
            {update.isSuccess && !isChanged
              ? 'Saved. Analyse again to use them.'
              : ''}
          </p>
        </div>
      )}
    </form>
  );
}
