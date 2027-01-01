import { fireEvent, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { setupMockApi } from '../test/mockApi';
import { renderApp } from '../test/renderApp';

const routeCases: Array<[string, string]> = [
  ['/', 'SynForge AI'],
  ['/how-it-works', 'How It Works'],
  ['/employees', 'Example AI Employees'],
  ['/pricing', 'Pricing'],
  ['/security', 'Security'],
  ['/sample-passport', 'Sample Trust Passport'],
  ['/onboarding', 'A few quick questions'],
  ['/connect/github', 'Connect GitHub'],
  ['/projects/new', 'New project'],
  ['/projects', 'Projects'],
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

setupMockApi();

describe('appRoutes (§12)', () => {
  it.each(routeCases)('renders %s', async (path, heading) => {
    renderApp(path);
    expect(
      await screen.findByRole('heading', { level: 1, name: heading }),
    ).toBeInTheDocument();
  });

  it('toggles the MobileNav More menu', async () => {
    renderApp('/app');
    const moreButton = await screen.findByRole('button', { name: 'More' });
    expect(moreButton).toHaveAttribute('aria-expanded', 'false');

    fireEvent.click(moreButton);
    expect(moreButton).toHaveAttribute('aria-expanded', 'true');
    expect(
      screen.getByRole('dialog', { name: 'More workspace links' }),
    ).toBeInTheDocument();
  });
});