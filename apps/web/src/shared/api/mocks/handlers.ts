import { http, HttpResponse } from 'msw';
import { mockMeResponse } from './me.fixture';

export const handlers = [
  http.get('*/api/v1/me', () => {
    return HttpResponse.json(mockMeResponse);
  }),
];