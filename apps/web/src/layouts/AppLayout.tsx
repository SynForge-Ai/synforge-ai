import {
  Activity,
  Bell,
  BookOpen,
  CalendarCheck,
  ClipboardList,
  FolderGit2,
  Settings,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import { SignOutButton } from '../features/auth/components/SignOutButton';
import { useActiveWorkspace, useMe } from '../features/auth/hooks';
import { Logo, OfflineBanner } from '../shared/ui';
import { MobileNav } from './MobileNav';

const sidebarItems = [
  { to: '/app', label: 'Today', icon: CalendarCheck },
  { to: '/work', label: 'Work', icon: ClipboardList },
  { to: '/team', label: 'My Team', icon: Users },
  { to: '/control-room', label: 'Control Room', icon: Activity },
  { to: '/projects', label: 'Projects', icon: FolderGit2 },
  { to: '/knowledge', label: 'Knowledge', icon: BookOpen },
  { to: '/trust', label: 'Trust', icon: ShieldCheck },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export function AppLayout() {
  const { data: me } = useMe();
  const { pathname } = useLocation();
  const activeIndex = sidebarItems.findIndex(
    ({ to }) => pathname === to || pathname.startsWith(`${to}/`),
  );
  const { workspace } = useActiveWorkspace();

  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-900">
      <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col gap-5 overflow-y-auto border-r border-slate-200 bg-white px-3.5 py-4.5 md:flex">
        <Link to="/app" className="px-2">
          <Logo workspaceName={workspace?.name} />
        </Link>

        <nav aria-label="Workspace navigation" className="relative grid gap-1">
          {activeIndex >= 0 && (
            <span
              aria-hidden="true"
              className="absolute inset-x-0 top-0 h-11 rounded-xl bg-zinc-950 transition-transform duration-400 ease-[cubic-bezier(.3,1.25,.4,1)]"
              // One row is 2.75rem high with a 0.25rem gap.
              style={{ transform: `translateY(${activeIndex * 3}rem)` }}
            />
          )}
          {sidebarItems.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                `relative flex h-11 items-center gap-3 rounded-xl px-3.5 text-sm font-medium transition-colors duration-300 ${
                  isActive
                    ? 'text-white'
                    : 'text-slate-700 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              <Icon className="h-4.5 w-4.5" aria-hidden="true" />
              {label}
            </NavLink>
          ))}
        </nav>

        <div className="mt-auto grid gap-2 border-t border-slate-200 pt-4">
          {me && (
            <p className="truncate px-2 text-sm text-slate-600">
              {me.user.name ?? me.user.email}
            </p>
          )}
          <SignOutButton />
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <OfflineBanner />
        {workspace?.stoppedAt && (
          <p
            role="status"
            className="bg-red-900 px-4 py-2 text-sm text-white sm:px-6"
          >
            This workspace is stopped. No run can start or continue.
          </p>
        )}
        <header className="flex items-center justify-between border-b border-slate-200 bg-white px-4 py-2.5 sm:px-6 md:justify-end">
          <Link to="/app" className="md:hidden">
            <Logo />
          </Link>
          <Link
            to="/notifications"
            aria-label="Notifications"
            className="grid h-11 w-11 place-items-center rounded-full text-slate-700 transition-colors hover:bg-slate-100 hover:text-slate-900"
          >
            <Bell className="h-5 w-5" aria-hidden="true" />
          </Link>
        </header>

        <main className="flex-1 p-4 pb-24 sm:p-6 md:pb-6">
          <Outlet />
        </main>
      </div>

      <MobileNav />
    </div>
  );
}
