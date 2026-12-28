import { Outlet } from 'react-router-dom';

// Placeholder pass-through guards. Real /me bootstrap, safe ?next redirect,
// and onboarding enforcement land in A1-01.
export function RequireAuth() {
  return <Outlet />;
}

export function RequireOnboarding() {
  return <Outlet />;
}