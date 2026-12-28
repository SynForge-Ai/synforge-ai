import { fireEvent, render, screen } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { AppProviders } from './providers';
import { appRoutes } from './router';

const routeCases: Array<[string, string]> = [
  ['/', 'SynForge AI'],
  ['/how-it-works', 'How It Works'],
  ['/employees', 'Example AI Employees'],
  ['/pricing', 'Pricing'],
  ['/security', 'Security'],
  ['/sample-passport', 'Sample Trust Passport'],
  ['/signin', 'Sign In'],
  ['/onboarding', 'Onboarding'],
  ['/connect/github', 'Connect GitHub'],
  ['/projects/new', 'New Project'],
  ['/projects', 'Projects'],
  ['/projects/proj-1', 'Project Detail'],
  ['/app', 'Today'],
  ['/team', 'My Team'],
  ['/team/hire', 'Hire AI Employee'],
  ['/team/emp-1', 'AI Employee Profile'],
  ['/team/emp-1/first-day', 'First Day Experience'],
  ['/work', 'Work'],
  ['/work/new', 'New Task'],
  ['/work/task-1', 'Task Detail'],
  ['/work/task-1/review', 'Review Result'],
  ['/work/task-1/passport', 'Trust Passport'],
  ['/knowledge', 'Knowledge'],
  ['/trust', 'Trust'],
  ['/trust/emp-1', 'Employee Trust Record'],
  ['/control-room', 'Control Room'],
  ['/notifications', 'Notifications'],
  ['/settings', 'Settings'],
  ['/settings/profile', 'Settings'],
  ['/does-not-exist', 'Page Not Found'],
];

function renderAt(path: string) {
  const router = createMemoryRouter(appRoutes, { initialEntries: [path] });
  return render(
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('appRoutes (§12)', () => {
  it.each(routeCases)('renders placeholder for %s', (path, heading) => {
    renderAt(path);
    expect(
      screen.getByRole('heading', { level: 1, name: heading }),
    ).toBeInTheDocument();
  });

  it('toggles the MobileNav More menu', () => {
    renderAt('/app');
    const moreButton = screen.getByRole('button', { name: 'More' });
    expect(moreButton).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(moreButton);
    expect(moreButton).toHaveAttribute('aria-expanded', 'true');
    expect(
      screen.getByRole('dialog', { name: 'More workspace links' }),
    ).toBeInTheDocument();
  });
});