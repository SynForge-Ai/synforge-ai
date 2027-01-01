import { Link, Outlet } from 'react-router-dom';
import { Logo, OfflineBanner, SetupSteps } from '../shared/ui';

/** Sign-in, onboarding and GitHub connection share this quiet header. */
export function SetupLayout() {
  return (
    <div className="flex min-h-screen flex-col bg-slate-50 text-slate-900">
      <OfflineBanner />
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-3 px-4 py-3.5 sm:px-6">
          <Link to="/">
            <Logo />
          </Link>
          <SetupSteps current="Setup" />
        </div>
      </header>
      <main className="w-full flex-1 px-4 py-8 sm:px-6 sm:py-10">
        <Outlet />
      </main>
    </div>
  );
}
