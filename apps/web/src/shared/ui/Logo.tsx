import { Shield } from 'lucide-react';

export function Logo({ workspaceName }: { workspaceName?: string }) {
  return (
    <span className="flex min-w-0 items-center gap-3">
      <span className="grid h-8 w-8 shrink-0 place-items-center rounded-[10px] bg-zinc-950 text-white">
        <Shield className="h-4.5 w-4.5" aria-hidden="true" />
      </span>
      <span className="min-w-0">
        <span className="block font-display text-[17px] leading-tight font-medium text-slate-900">
          SynForge AI
        </span>
        {workspaceName && (
          <span className="block truncate font-mono text-xs text-slate-600">
            {workspaceName}
          </span>
        )}
      </span>
    </span>
  );
}
