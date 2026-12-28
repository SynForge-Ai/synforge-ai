import { Link, NavLink, Outlet } from 'react-router-dom';
import { Bell } from 'lucide-react';
import { MobileNav } from './MobileNav';

const sidebarItems = [
  { to: '/app', label: 'Today' },
  { to: '/work', label: 'Work' },
  { to: '/projects', label: 'Projects' },
  { to: '/team', label: 'My Team' },
  { to: '/knowledge', label: 'Knowledge' },
  { to: '/trust', label: 'Trust' },
  { to: '/control-room', label: 'Control Room' },
  { to: '/notifications', label: 'Notifications' },
  { to: '/settings', label: 'Settings' },
];

export function AppLayout() {
  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-900">
      <aside className="hidden w-60 shrink-0 flex-col border-r border-slate-200 bg-white md:flex">
        <div className="border-b border-slate-200 px-5 py-4">
          <Link to="/app" className="text-lg font-semibold tracking-tight">
            SynForge AI
          </Link>
        </div>

        <nav aria-label="Workspace navigation" className="flex-1 space-y-1 p-3">
          {sidebarItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) =>
                `block rounded-lg px-3 py-2 text-sm transition ${
                  isActive
                    ? 'bg-slate-900 font-medium text-white'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex items-center justify-between border-b border-slate-200 bg-white px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <Link
              to="/app"
              className="text-base font-semibold tracking-tight md:hidden"
            >
              SynForge AI
            </Link>
            <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
              Workspace: Active
            </span>
          </div>

          <Link
            to="/notifications"
            aria-label="Notifications"
            className="rounded-lg p-2 text-slate-600 transition hover:bg-slate-100 hover:text-slate-900"
          >
            <Bell className="h-5 w-5" aria-hidden="true" />
          </Link>
        </header>

        <main className="flex-1 p-4 pb-20 sm:p-6 md:pb-6">
          <Outlet />
        </main>
      </div>

      <MobileNav />
    </div>
  );
}