import { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Activity, ClipboardList, Home, Menu, Users, X } from 'lucide-react';
import { SignOutButton } from '../features/auth/components/SignOutButton';

const primaryTabs = [
  { to: '/app', label: 'Today', icon: Home },
  { to: '/work', label: 'Work', icon: ClipboardList },
  { to: '/team', label: 'Team', icon: Users },
  { to: '/control-room', label: 'Control', icon: Activity },
];

const moreLinks = [
  { to: '/projects', label: 'Projects' },
  { to: '/knowledge', label: 'Knowledge' },
  { to: '/trust', label: 'Trust' },
  { to: '/notifications', label: 'Notifications' },
  { to: '/settings', label: 'Settings' },
];

export function MobileNav() {
  const [moreOpen, setMoreOpen] = useState(false);

  return (
    <div className="md:hidden">
      {moreOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/40"
          onClick={() => setMoreOpen(false)}
          aria-hidden="true"
        />
      )}

      {moreOpen && (
        <div
          role="dialog"
          aria-label="More workspace links"
          className="fixed right-3 bottom-18 left-3 z-50 sf-pop rounded-2xl border border-slate-200 bg-white p-2 shadow-lg"
        >
          <div className="mb-1 flex items-center justify-between px-3 py-1.5">
            <span className="text-xs font-semibold text-slate-600">
              More
            </span>
            <button
              type="button"
              onClick={() => setMoreOpen(false)}
              aria-label="Close menu"
              className="rounded-md p-1 text-slate-600 hover:bg-slate-100 hover:text-slate-900"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
          <ul className="space-y-0.5">
            {moreLinks.map((item) => (
              <li key={item.to}>
                <Link
                  to={item.to}
                  onClick={() => setMoreOpen(false)}
                  className="block rounded-xl px-3 py-3 text-sm text-slate-700 hover:bg-slate-100 hover:text-slate-900"
                >
                  {item.label}
                </Link>
              </li>
            ))}
          </ul>
          <div className="mt-1 border-t border-slate-200 pt-1">
            <SignOutButton />
          </div>
        </div>
      )}

      <nav
        aria-label="Mobile navigation"
        className="fixed right-0 bottom-0 left-0 z-40 border-t border-slate-200 bg-white"
      >
        <ul className="grid grid-cols-5">
          {primaryTabs.map(({ to, label, icon: Icon }) => (
            <li key={to}>
              <NavLink
                to={to}
                className={({ isActive }) =>
                  `flex flex-col items-center gap-1 py-2.5 text-xs font-medium ${
                    isActive
                      ? 'text-slate-900'
                      : 'text-slate-600 hover:text-slate-900'
                  }`
                }
              >
                <Icon className="h-5 w-5" aria-hidden="true" />
                <span>{label}</span>
              </NavLink>
            </li>
          ))}
          <li>
            <button
              type="button"
              aria-expanded={moreOpen}
              onClick={() => setMoreOpen((open) => !open)}
              className="flex w-full flex-col items-center gap-1 py-2.5 text-xs font-medium text-slate-600 hover:text-slate-900"
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
              <span>More</span>
            </button>
          </li>
        </ul>
      </nav>
    </div>
  );
}