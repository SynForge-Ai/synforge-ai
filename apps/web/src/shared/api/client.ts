import axios, { type AxiosRequestConfig } from 'axios';

declare module 'axios' {
  export interface AxiosRequestConfig {
    idempotencyKey?: string;
  }
}

export interface ApiErrorDetail {
  field?: string;
  issue: string;
}

interface ServerErrorPayload {
  error?: {
    code?: string;
    message?: string;
    details?: ApiErrorDetail[];
    requestId?: string;
  };
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: ApiErrorDetail[];
  readonly requestId?: string;

  constructor(params: {
    status: number;
    code: string;
    message: string;
    details?: ApiErrorDetail[];
    requestId?: string;
  }) {
    super(params.message);
    this.name = 'ApiClientError';
    this.status = params.status;
    this.code = params.code;
    this.details = params.details ?? [];
    this.requestId = params.requestId;
  }
}

export function isApiClientError(value: unknown): value is ApiClientError {
  return value instanceof ApiClientError;
}

let activeWorkspaceId: string | null = null;
let fallbackCsrfToken: string | null = null;

export function setWorkspaceId(workspaceId: string | null) {
  activeWorkspaceId = workspaceId;
}

export function getWorkspaceId(): string | null {
  return activeWorkspaceId;
}

export function setCsrfToken(token: string | null) {
  fallbackCsrfToken = token;
}

export function readCookie(name: string): string | null {
  if (typeof document === 'undefined' || !document.cookie) return null;

  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    const eqIndex = trimmed.indexOf('=');
    if (eqIndex === -1) continue;
    if (trimmed.slice(0, eqIndex) === name) {
      return decodeURIComponent(trimmed.slice(eqIndex + 1));
    }
  }
  return null;
}

export function createIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

export function mapApiError(error: unknown): ApiClientError {
  if (isApiClientError(error)) return error;

  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0;
    const data = error.response?.data as ServerErrorPayload | undefined;
    const apiError = data?.error;

    if (apiError?.code && apiError.message) {
      return new ApiClientError({
        status,
        code: apiError.code,
        message: apiError.message,
        details: apiError.details,
        requestId: apiError.requestId,
      });
    }

    if (!error.response) {
      return new ApiClientError({
        status: 0,
        code: 'NETWORK_ERROR',
        message: 'Unable to reach the server. Check your connection and retry.',
      });
    }

    return new ApiClientError({
      status,
      code: 'HTTP_ERROR',
      message: error.message || `Request failed with status ${status}.`,
    });
  }

  return new ApiClientError({
    status: 0,
    code: 'UNKNOWN_ERROR',
    message: 'An unexpected error occurred.',
  });
}

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  withCredentials: true,
  headers: {
    Accept: 'application/json',
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  if (activeWorkspaceId) {
    config.headers.set('X-Workspace-Id', activeWorkspaceId);
  }

  const method = (config.method ?? 'GET').toUpperCase();
  if (MUTATING_METHODS.has(method)) {
    const csrfToken = readCookie('XSRF-TOKEN') ?? fallbackCsrfToken;
    if (csrfToken) {
      config.headers.set('X-CSRF-Token', csrfToken);
    }
  }

  if (config.idempotencyKey) {
    config.headers.set('Idempotency-Key', config.idempotencyKey);
  }

  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => Promise.reject(mapApiError(error)),
);

export async function apiRequest<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await apiClient.request<T>(config);
  return response.data;
}