import type { ReactNode } from 'react';

export interface EmptyStateProps {
  title: string;
  description: string;
  icon?: ReactNode;
  action?: ReactNode;
  className?: string;
}

export function EmptyState({
  title,
  description,
  icon,
  action,
  className = '',
}: EmptyStateProps) {
  return (
    <div
      className={`flex flex-col items-center justify-center sf-pop rounded-2xl border border-dashed border-slate-300 bg-white px-6 py-10 text-center ${className}`.trim()}
    >
      {icon && (
        <div
          aria-hidden="true"
          className="mb-3 rounded-full bg-slate-100 p-3 text-slate-600"
        >
          {icon}
        </div>
      )}
      <h3 className="font-display text-lg font-medium text-slate-900">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-slate-600">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}