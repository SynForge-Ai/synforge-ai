import { describe, expect, it } from 'vitest';
import { safeNext, withNext } from './safeNext';

describe('safeNext (§12.2)', () => {
  it.each([
    'https://evil.test',
    '//evil.test',
    '/\\evil.test',
    '/./..//evil.test',
    '/\t/evil.test',
    'javascript:alert(1)',
    'projects',
    '/signin?next=/app',
    '/api/v1/me',
    `/${'a'.repeat(600)}`,
    '',
    null,
  ])('falls back for %j', (value) => {
    expect(safeNext(value)).toBe('/app');
  });

  it('keeps a same-origin path with its query and hash', () => {
    expect(safeNext('/projects/1?tab=a#b')).toBe('/projects/1?tab=a#b');
  });

  it('round-trips through the sign-in link', () => {
    const link = withNext('/signin', '/projects?x=1');
    const next = new URLSearchParams(link.split('?')[1]).get('next');
    expect(safeNext(next)).toBe('/projects?x=1');
    expect(withNext('/signin', '/app')).toBe('/signin');
  });
});
