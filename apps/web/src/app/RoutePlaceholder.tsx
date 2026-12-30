import { Link, useParams } from 'react-router-dom';

interface RoutePlaceholderProps {
  title: string;
  routePattern: string;
  description: string;
  suggestedLink?: { to: string; label: string };
}

export function RoutePlaceholder({
  title,
  routePattern,
  description,
  suggestedLink,
}: RoutePlaceholderProps) {
  const params = useParams();
  const entries = Object.entries(params).filter(([, value]) => Boolean(value));

  return (
    <section className="mx-auto max-w-3xl space-y-4">
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <p className="font-mono text-xs text-slate-500">{routePattern}</p>
        <h1 className="mt-1 text-2xl font-semibold text-slate-900">{title}</h1>
        <p className="mt-2 text-sm text-slate-600">{description}</p>

        {entries.length > 0 && (
          <dl className="mt-4 flex flex-wrap gap-3 border-t border-slate-100 pt-4 text-xs">
            {entries.map(([key, value]) => (
              <div
                key={key}
                className="rounded-md bg-slate-100 px-2.5 py-1 text-slate-700"
              >
                <dt className="inline font-medium">{key}: </dt>
                <dd className="inline font-mono">{value}</dd>
              </div>
            ))}
          </dl>
        )}

        {suggestedLink && (
          <div className="mt-5">
            <Link
              to={suggestedLink.to}
              className="inline-flex items-center rounded-lg bg-slate-900 px-3.5 py-2 text-sm font-medium text-white transition hover:bg-slate-700"
            >
              {suggestedLink.label}
            </Link>
          </div>
        )}
      </div>
    </section>
  );
}