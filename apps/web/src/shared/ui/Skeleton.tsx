export interface SkeletonProps {
  /** Announced to screen readers while content loads. */
  label: string;
  rows?: number;
  className?: string;
}

export function Skeleton({ label, rows = 3, className = '' }: SkeletonProps) {
  return (
    <div role="status" className={`space-y-3 ${className}`.trim()}>
      <span className="sr-only">{label}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div
          key={index}
          aria-hidden="true"
          className="h-16 animate-pulse rounded-2xl bg-slate-200/70"
        />
      ))}
    </div>
  );
}
