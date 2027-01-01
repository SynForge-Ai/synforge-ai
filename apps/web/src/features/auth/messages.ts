import { mapApiError } from '../../shared/api/client';

export function requestCodeError(error: unknown): string {
  const { code, message } = mapApiError(error);
  if (code === 'RATE_LIMITED') {
    return 'Too many codes requested. Wait a few minutes, then try again.';
  }
  if (code === 'VALIDATION_FAILED') return 'Enter a valid email address.';
  return message;
}

export function verifyCodeError(error: unknown): string {
  const { code, message } = mapApiError(error);
  if (code === 'UNAUTHENTICATED') {
    return 'That code is wrong or has expired. Check it, or send a new one.';
  }
  if (code === 'RATE_LIMITED') {
    return 'Too many attempts. Wait a few minutes, then send a new code.';
  }
  return message;
}
