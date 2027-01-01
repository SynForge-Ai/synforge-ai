import type { HTMLAttributes, ReactNode } from 'react';

export interface CardProps extends Omit<HTMLAttributes<HTMLDivElement>, 'title'> {
  title?: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  footer?: ReactNode;
}

export function Card({
  title,
  description,
  action,
  footer,
  className = '',
  children,
  ...props
}: CardProps) {
  const hasHeader = Boolean(title || description || action);

  return (
    <section
      className={`rounded-2xl border border-slate-200 bg-white shadow-sm ${className}`.trim()}
      {...props}
    >
      {hasHeader && (
        <header className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 px-5 py-4">
          <div className="min-w-0">
            {title && (
              <h2 className="font-display text-[19px] leading-snug font-medium text-slate-900">{title}</h2>
            )}
            {description && (
              <p className="mt-1 text-sm text-slate-600">{description}</p>
            )}
          </div>
          {action && <div className="shrink-0">{action}</div>}
        </header>
      )}

      <div className="px-5 py-4">{children}</div>

      {footer && (
        <footer className="border-t border-slate-100 bg-slate-50 px-5 py-3 rounded-b-2xl">
          {footer}
        </footer>
      )}
    </section>
  );
}