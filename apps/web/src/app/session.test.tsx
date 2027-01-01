import { act, fireEvent, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { MOCK_CODE, mockDb, resetMockDb } from '../shared/api/mocks/db';
import { mockError } from '../shared/api/mocks/handlers';
import { server } from '../shared/api/mocks/server';
import { setupMockApi } from '../test/mockApi';
import { renderApp } from '../test/renderApp';

setupMockApi();

const signInHeading = { name: 'Sign in to SynForge' };

async function requestCode() {
  fireEvent.change(await screen.findByLabelText('Work email'), {
    target: { value: 'dev@example.com' },
  });
  fireEvent.click(screen.getByRole('button', { name: /Send 6-digit/ }));
  return screen.findByLabelText('6-digit code');
}

describe('session and guards (A1-01)', () => {
  it('sends a signed-out person to sign-in and remembers the page', async () => {
    resetMockDb({ signedIn: false });
    const { currentPath } = renderApp('/projects?x=1');
    await screen.findByRole('heading', signInHeading);
    expect(currentPath()).toBe('/signin?next=%2Fprojects%3Fx%3D1');
  });

  it('shows an error with retry, not sign-in, when the server is unreachable', async () => {
    server.use(http.get('*/api/v1/me', () => HttpResponse.error()));
    const { currentPath } = renderApp('/app');
    // The client retries once first, after about a second.
    await screen.findByText(
      'Could not open your workspace',
      {},
      { timeout: 4000 },
    );
    expect(currentPath()).toBe('/app');

    server.resetHandlers();
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Today' }),
    ).toBeInTheDocument();
  });

  it('returns to sign-in when the session ends during use', async () => {
    const { navigate, currentPath } = renderApp('/app');
    await screen.findByRole('heading', { level: 1, name: 'Today' });
    mockDb.signedIn = false;
    act(() => navigate('/projects'));
    await screen.findByRole('heading', signInHeading);
    expect(currentPath()).toBe('/signin?next=%2Fprojects');
  });

  it('sends an unfinished person to onboarding', async () => {
    mockDb.me.onboarding.completedAt = null;
    const { currentPath } = renderApp('/projects');
    await screen.findByRole('heading', { name: 'A few quick questions' });
    expect(currentPath()).toBe('/onboarding?next=%2Fprojects');
  });
});

describe('sign-in and onboarding (A1-02)', () => {
  it('ignores an external next value', async () => {
    resetMockDb({ signedIn: false });
    renderApp('/signin?next=https://evil.test');
    const link = await screen.findByRole('link', { name: /GitHub/ });
    expect(link).toHaveAttribute(
      'href',
      '/api/v1/auth/github/start?next=%2Fapp',
    );
  });

  it('rejects an invalid email without calling the server', async () => {
    resetMockDb({ signedIn: false });
    renderApp('/signin');
    fireEvent.change(await screen.findByLabelText('Work email'), {
      target: { value: 'nope' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-digit/ }));
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Enter a valid email address.',
    );
  });

  it('explains a wrong code, then signs in with the right one', async () => {
    resetMockDb({ signedIn: false });
    const { currentPath } = renderApp('/signin?next=/projects');
    const input = await requestCode();
    fireEvent.change(input, { target: { value: '000000' } });
    expect(await screen.findByRole('alert')).toHaveTextContent('wrong or has');

    fireEvent.change(screen.getByLabelText('6-digit code'), {
      target: { value: MOCK_CODE },
    });
    await screen.findByRole('heading', { level: 1, name: 'Projects' });
    expect(currentPath()).toBe('/projects');
  });

  it('explains a rate limit', async () => {
    resetMockDb({ signedIn: false });
    server.use(
      http.post('*/api/v1/auth/email/request', () =>
        mockError(429, 'RATE_LIMITED', 'Slow down.'),
      ),
    );
    renderApp('/signin');
    fireEvent.change(await screen.findByLabelText('Work email'), {
      target: { value: 'dev@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-digit/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Too many codes requested',
    );
  });

  it('lets a person skip one question, then continues to GitHub', async () => {
    mockDb.me.onboarding.completedAt = null;
    const { currentPath } = renderApp('/onboarding');
    fireEvent.click(
      await screen.findByRole('button', { name: 'Skip this question' }),
    );
    fireEvent.click(screen.getByLabelText('2 to 10'));
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    fireEvent.click(screen.getByLabelText('Fixing bugs'));
    fireEvent.click(screen.getByRole('button', { name: 'Finish' }));
    await waitFor(() => expect(currentPath()).toBe('/connect/github'));
    expect(mockDb.me.onboarding).toMatchObject({
      role: null,
      teamSize: '2-10',
      mainProblem: 'bug fixes',
    });
  });
});
