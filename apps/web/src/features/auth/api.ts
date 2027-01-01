import { apiRequest } from '../../shared/api/client';
import type { Schemas } from '../../shared/api/types';

export type Me = Schemas['MeResponse'];
export type OAuthProvider = 'github' | 'google';

export function getMe() {
  return apiRequest<Me>({ method: 'GET', url: '/me' });
}

export function requestEmailCode(data: Schemas['EmailCodeRequest']) {
  return apiRequest<Schemas['StatusMessage']>({
    method: 'POST',
    url: '/auth/email/request',
    data,
  });
}

export function verifyEmailCode(data: Schemas['EmailCodeVerifyRequest']) {
  return apiRequest<Schemas['AuthUserResponse']>({
    method: 'POST',
    url: '/auth/email/verify',
    data,
  });
}

export function logout() {
  return apiRequest<void>({ method: 'POST', url: '/auth/logout' });
}

/** A full page navigation, not an XHR: the server answers with redirects. */
export function oauthStartUrl(provider: OAuthProvider, next: string): string {
  const base = import.meta.env.VITE_API_BASE_URL || '/api/v1';
  return `${base}/auth/${provider}/start?next=${encodeURIComponent(next)}`;
}
