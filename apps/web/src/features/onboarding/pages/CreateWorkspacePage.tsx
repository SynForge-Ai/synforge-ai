import { useState, type FormEvent } from 'react';
import { createIdempotencyKey, mapApiError } from '../../../shared/api/client';
import { Button, InlineError } from '../../../shared/ui';
import { useCreateWorkspace } from '../hooks';

/** Shown in place when a signed-in user belongs to no workspace. */
export function CreateWorkspacePage() {
  const [name, setName] = useState('');
  // One key per form, so a retry after a lost reply cannot create a second one.
  const [key] = useState(createIdempotencyKey);
  const create = useCreateWorkspace();

  function submit(event: FormEvent) {
    event.preventDefault();
    if (name.trim()) create.mutate({ name: name.trim(), key });
  }

  return (
    <form
      onSubmit={submit}
      className="sf-rise mx-auto grid w-full max-w-md gap-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8"
    >
      <h1 className="font-display text-[27px] leading-tight font-medium">
        Name your workspace
      </h1>
      <p className="text-sm text-slate-600">
        A workspace holds your projects, AI employees and spending limits.
      </p>
      <label htmlFor="workspace-name" className="text-sm">
        Workspace name
      </label>
      <input
        id="workspace-name"
        value={name}
        maxLength={100}
        autoComplete="organization"
        onChange={(event) => setName(event.target.value)}
        className="min-h-11 w-full rounded-xl border border-slate-300 bg-slate-100 px-3.5 text-base focus-visible:outline-2 focus-visible:outline-indigo-600"
      />
      {create.isError && (
        <InlineError>{mapApiError(create.error).message}</InlineError>
      )}
      <Button type="submit" disabled={!name.trim()} isLoading={create.isPending}>
        Create workspace
      </Button>
    </form>
  );
}
