import { Link, NavLink, Outlet } from 'react-router-dom';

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
          <Link to="/" className="text-lg font-semibold tracking-tight">
            SynForge AI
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
              className="rounded-lg bg-slate-900 px-3 py-1.5 font-medium text-white transition hover:bg-slate-700"
            >
              Sign in
            </Link>
          </nav>
        </div>
      </header>

      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8 sm:px-6">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white py-4 text-center text-xs text-slate-500">
        SynForge AI — placeholder shell (A0-01)
      </footer>
    </div>
  );
}