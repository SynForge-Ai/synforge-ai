import { http, HttpResponse } from 'msw';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import {
  apiRequest,
  isApiClientError,
  setCsrfToken,
  setWorkspaceId,
} from './client';
import { mockMeResponse } from './mocks/me.fixture';
import { server } from './mocks/server';

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => {
  server.resetHandlers();
  setWorkspaceId(null);
  setCsrfToken(null);
  document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/';
});
afterAll(() => server.close());

describe('apiClient and MSW mock (A0-03)', () => {
  it('serves GET /me from MSW mock', async () => {
    const data = await apiRequest<typeof mockMeResponse>({
      method: 'GET',
      url: '/me',
    });
    expect(data).toEqual(mockMeResponse);
  });

  it('attaches workspace, CSRF, and idempotency headers on mutating requests', async () => {
    let seenHeaders: Record<string, string | null> = {};

    server.use(
      http.post('*/api/v1/tasks', ({ request }) => {
        seenHeaders = {
          workspace: request.headers.get('X-Workspace-Id'),
          csrf: request.headers.get('X-CSRF-Token'),
          idempotency: request.headers.get('Idempotency-Key'),
        };
        return HttpResponse.json({ id: 'task-1', state: 'draft', version: 0 });
      }),
    );

    setWorkspaceId('ws-123');
    document.cookie = 'XSRF-TOKEN=csrf-abc; path=/';

    await apiRequest({
      method: 'POST',
      url: '/tasks',
      data: { request: 'Validate email' },
      idempotencyKey: 'idem-001',
    });

    expect(seenHeaders).toEqual({
      workspace: 'ws-123',
      csrf: 'csrf-abc',
      idempotency: 'idem-001',
    });
  });

  it('maps §14.4 backend error responses into ApiClientError', async () => {
    server.use(
      http.post('*/api/v1/tasks/t-1/execute', () => {
        return HttpResponse.json(
          {
            error: {
              code: 'CONTRACT_NOT_APPROVED',
              message: 'Approve the Work Contract before starting.',
              details: [{ field: 'contractId', issue: 'status is draft' }],
              requestId: '01JTEST',
            },
          },
          { status: 422 },
        );
      }),
    );

    try {
      await apiRequest({ method: 'POST', url: '/tasks/t-1/execute' });
      expect.unreachable('Expected apiRequest to reject');
    } catch (error) {
      expect(isApiClientError(error)).toBe(true);
      if (isApiClientError(error)) {
        expect(error.status).toBe(422);
        expect(error.code).toBe('CONTRACT_NOT_APPROVED');
        expect(error.details).toEqual([
          { field: 'contractId', issue: 'status is draft' },
        ]);
        expect(error.requestId).toBe('01JTEST');
      }
    }
  });
});