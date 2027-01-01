import type { CSSProperties } from 'react';
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { safeNext } from '../../../shared/lib/safeNext';
import { EmailCodeForm } from '../components/EmailCodeForm';
import { OAuthButtons } from '../components/OAuthButtons';
import { useMe } from '../hooks';

const promises = [
  {
    title: 'You approve the plan',
    body: 'Nothing runs until you accept a Work Contract with a cost limit.',
  },
  {
    title: 'You see the evidence',
    body: 'SynForge runs the checks itself. AI employees cannot report their own results.',
  },
  {
    title: 'You decide what ships',
    body: 'AI employees cannot approve work, merge it or raise a limit.',
  },
];

export function SignInPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const next = safeNext(params.get('next'));
  const me = useMe();

  // The form shows at once. Someone already signed in is sent on.
  if (me.data && !me.isError) return <Navigate to={next} replace />;

  return (
    <div className="mx-auto grid w-full max-w-5xl items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
      <section className="sf-rise grid gap-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-7">
        <div>
          <h1 className="font-display text-[27px] leading-tight font-medium">
            Sign in to SynForge
          </h1>
          <p className="mt-2 text-sm text-slate-600">
            Use GitHub, Google or a one-time email code. Signing in shares your
            identity only. Repository access is a separate step.
          </p>
        </div>
        <OAuthButtons next={next} />
        <div className="flex items-center gap-3 text-sm text-slate-600">
          <span className="h-px flex-1 bg-slate-200" />
          or email code
          <span className="h-px flex-1 bg-slate-200" />
        </div>
        <EmailCodeForm onSignedIn={() => navigate(next, { replace: true })} />
      </section>

      <section
        className="sf-rise rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-7"
        style={{ '--sf-delay': '90ms' } as CSSProperties}
      >
        <h2 className="font-display text-[22px] font-medium">
          You stay in control
        </h2>
        <ul className="mt-5 grid gap-3">
          {promises.map(({ title, body }) => (
            <li
              key={title}
              className="rounded-xl border border-slate-200 bg-slate-100 p-4"
            >
              <h3 className="font-semibold">{title}</h3>
              <p className="mt-0.5 text-sm text-slate-600">{body}</p>
            </li>
          ))}
        </ul>
        <Link
          to="/sample-passport"
          className="mt-5 inline-flex min-h-11 items-center text-sm font-medium text-indigo-700 underline underline-offset-4"
        >
          See a sample Trust Passport
        </Link>
      </section>
    </div>
  );
}
