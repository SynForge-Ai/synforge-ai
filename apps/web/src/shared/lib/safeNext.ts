export const DEFAULT_NEXT = '/app';

const MAX_NEXT_LENGTH = 500;

/** True for control characters, which browsers strip from URLs before parsing. */
function hasControlCharacter(value: string): boolean {
  for (let i = 0; i < value.length; i += 1) {
    const code = value.charCodeAt(i);
    if (code < 32 || code === 127) return true;
  }
  return false;
}

/**
 * Accepts only a relative, same-origin app path (§12.2). Anything else, such as
 * `https://evil.test`, `//evil.test` or `/\evil.test`, falls back to the default.
 */
export function safeNext(
  raw: string | null | undefined,
  fallback: string = DEFAULT_NEXT,
): string {
  if (!raw || raw.length > MAX_NEXT_LENGTH) return fallback;
  if (!raw.startsWith('/') || raw.startsWith('//')) return fallback;
  if (raw.includes('\\') || hasControlCharacter(raw)) return fallback;

  let url: URL;
  try {
    url = new URL(raw, window.location.origin);
  } catch {
    return fallback;
  }

  if (url.origin !== window.location.origin) return fallback;
  // `/./..//evil.test` normalises to a protocol-relative path.
  if (url.pathname.startsWith('//')) return fallback;
  // Never loop back to sign-in or hand a page navigation to the API.
  if (url.pathname === '/signin' || url.pathname.startsWith('/api/')) {
    return fallback;
  }

  return `${url.pathname}${url.search}${url.hash}`;
}

export function withNext(path: string, next: string): string {
  return next === DEFAULT_NEXT
    ? path
    : `${path}?next=${encodeURIComponent(next)}`;
}
