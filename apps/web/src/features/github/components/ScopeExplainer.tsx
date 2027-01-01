import { Ban, Check } from 'lucide-react';
import type { GitHubPermission } from '../api';

/** Permissions the SynForge GitHub App never asks for (Reference §15.1). */
const neverRequested = ['Workflows', 'Administration', 'Secrets'];

const levelLabel: Record<GitHubPermission['level'], string> = {
  read: 'Read',
  write: 'Read and write',
};

export function ScopeExplainer({
  permissions,
}: {
  permissions: GitHubPermission[];
}) {
  return (
    <div className="grid gap-3 md:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
      <section className="rounded-xl border border-slate-200 bg-slate-100 p-4">
        <h3 className="text-sm font-medium text-emerald-800">
          What SynForge asks for
        </h3>
        <ul className="mt-3 grid gap-3">
          {permissions.map(({ permission, level, reason }) => (
            <li key={permission} className="flex gap-2.5 text-sm">
              <Check
                className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700"
                aria-hidden="true"
              />
              <span>
                <span className="font-semibold">{permission}</span>
                <span className="text-slate-600">
                  {' '}
                  ({levelLabel[level]}). {reason}
                </span>
              </span>
            </li>
          ))}
        </ul>
      </section>
      <section className="rounded-xl border border-slate-200 bg-slate-100 p-4">
        <h3 className="text-sm font-medium text-red-800">What it never gets</h3>
        <ul className="mt-3 grid gap-3">
          {neverRequested.map((permission) => (
            <li key={permission} className="flex gap-2.5 text-sm">
              <Ban
                className="mt-0.5 h-4 w-4 shrink-0 text-red-700"
                aria-hidden="true"
              />
              <span className="font-semibold">{permission}</span>
            </li>
          ))}
        </ul>
        <p className="mt-3 text-sm text-slate-600">
          AI employees never hold a GitHub token, and only a person can merge.
        </p>
      </section>
    </div>
  );
}
