import { Link, NavLink, Outlet } from 'react-router-dom';
import { Logo } from '../shared/ui';

const publicNavItems = [
  { to: '/how-it-works', label: 'How it works' },
  { to: '/employees', label: 'Employees' },
  { to: '/pricing', label: 'Pricing' },
  { to: '/security', label: 'Security' },
  { to: '/sample-passport', label: 'Sample Passport' },
];

export function PublicLayout() {
  return (
    <div className="flex min-h-screen flex-col bg-slate-50 text-slate-900">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-4 px-4 py-3 sm:px-6">
          <Link to="/">
            <Logo />
          </Link>

          <nav
            aria-label="Public navigation"
            className="flex flex-wrap items-center gap-4 text-sm"
          >
            {publicNavItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  isActive
                    ? 'font-medium text-slate-900'
                    : 'text-slate-600 transition hover:text-slate-900'
                }
              >
                {item.label}
              </NavLink>
            ))}
            <Link
              to="/signin"
              className="inline-flex min-h-10 items-center rounded-full bg-zinc-950 px-5 font-medium text-white transition hover:bg-zinc-800"
            >
              Sign in
            </Link>
          </nav>
        </div>
      </header>

      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8 sm:px-6">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white py-4 text-center text-xs text-slate-600">
        SynForge AI
      </footer>
    </div>
  );
}