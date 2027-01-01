import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockConnection, mockDb, resetMockDb } from '../../shared/api/mocks/db';
import { setupMockApi } from '../../test/mockApi';
import { renderApp } from '../../test/renderApp';
import { CheckResultRow } from './components/CheckResultRow';
import { LimitationList } from './components/LimitationList';

setupMockApi();

describe('GitHub and projects (A1-03)', () => {
  it('explains the permissions before asking for access', async () => {
    renderApp('/connect/github');
    await screen.findByText('What SynForge asks for');
    expect(screen.getByText('Administration')).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: /Choose repositories on GitHub/ }),
    ).toHaveAttribute('href', expect.stringMatching(/^https:\/\/github\.com\//));
  });

  it('works without GitHub through the sample project', async () => {
    renderApp('/connect/github');
    fireEvent.click(
      await screen.findByRole('button', { name: 'Use the sample project' }),
    );
    expect(
      await screen.findByText(/Contains one known bug/, {}, { timeout: 4000 }),
    ).toBeInTheDocument();
  });

  it('reports a failed build honestly', async () => {
    resetMockDb({ connection: { ...mockConnection } });
    renderApp('/projects/new');
    fireEvent.click(await screen.findByRole('radio', { name: /broken-build/ }));
    fireEvent.click(screen.getByRole('button', { name: /Analyse and continue/ }));
    await screen.findByText(
      'The build failed, so tests did not run',
      {},
      { timeout: 4000 },
    );
    expect(screen.getByText('Failed')).toBeInTheDocument();
    expect(screen.getByText('Not run')).toBeInTheDocument();
    expect(screen.queryByText('Passed')).not.toBeInTheDocument();
  });

  it('disconnects only after confirmation', async () => {
    resetMockDb({ connection: { ...mockConnection } });
    renderApp('/connect/github');
    fireEvent.click(await screen.findByRole('button', { name: 'Disconnect' }));
    expect(mockDb.connection.status).toBe('active');
    fireEvent.click(
      within(screen.getByRole('dialog')).getByRole('button', {
        name: 'Disconnect',
      }),
    );
    await waitFor(() => expect(mockDb.connection.status).toBe('revoked'));
    expect(await screen.findByText(/Access was removed/)).toBeInTheDocument();
  });

  it('does not offer owner actions to a member', async () => {
    mockDb.me.workspaces[0].role = 'member';
    renderApp('/projects/new');
    expect(
      await screen.findByText('Ask an owner to add a project'),
    ).toBeInTheDocument();
  });

  it('shows one message for a missing project', async () => {
    renderApp('/projects/not-mine');
    expect(await screen.findByText('Project not found')).toBeInTheDocument();
  });

  it('shows a missing check result as not run', () => {
    render(<CheckResultRow name="Tests" result={null} />);
    expect(screen.getByText('Not run')).toBeInTheDocument();
  });

  it('renders limitation text as text', () => {
    render(<LimitationList limitations={['<img src=x onerror=alert(1)>']} />);
    expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeInTheDocument();
    expect(document.querySelector('img')).toBeNull();
  });
});
