import { afterAll, afterEach, beforeAll, beforeEach } from 'vitest';
import { setCsrfToken, setWorkspaceId } from '../shared/api/client';
import { resetMockDb } from '../shared/api/mocks/db';
import { server } from '../shared/api/mocks/server';

/** Call once at the top of a test file that talks to the mock API. */
export function setupMockApi() {
  beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
  beforeEach(() => resetMockDb());
  afterEach(() => {
    server.resetHandlers();
    setWorkspaceId(null);
    setCsrfToken(null);
  });
  afterAll(() => server.close());
}
