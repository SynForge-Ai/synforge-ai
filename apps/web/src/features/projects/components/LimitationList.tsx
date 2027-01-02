import { TriangleAlert } from 'lucide-react';

export function LimitationList({ limitations }: { limitations: string[] }) {
  if (limitations.length === 0) {
    return (
      <p className="text-sm text-slate-600">
        The analysis reported no limitations.
      </p>
    );
  }
  return (
    <ul className="grid gap-2">
      {limitations.map((limitation, index) => (
        <li
          key={`${index}-${limitation}`}
          className="sf-slide flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
          style={{ animationDelay: `${Math.min(index, 8) * 60}ms` }}
        >
          <TriangleAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span className="min-w-0 break-words">{limitation}</span>
        </li>
      ))}
    </ul>
  );
}
