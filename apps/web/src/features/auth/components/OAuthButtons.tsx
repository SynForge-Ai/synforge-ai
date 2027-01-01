import type { MouseEvent } from 'react';
import { CircleUserRound, CodeXml } from 'lucide-react';
import { buttonClasses } from '../../../shared/ui';
import { oauthStartUrl, type OAuthProvider } from '../api';

async function handleMockSignIn(event: MouseEvent, next: string) {
  event.preventDefault();
  const { signInMockUser } = await import('../../../shared/api/mocks/db');
  signInMockUser();
  window.location.assign(next);
}

export function OAuthButtons({ next }: { next: string }) {
  // Mocks cannot intercept a page navigation, so local mock mode signs in here.
  const useMocks = import.meta.env.VITE_USE_MOCKS === 'true';
  const linkProps = (provider: OAuthProvider) => ({
    href: oauthStartUrl(provider, next),
    onClick: useMocks
      ? (event: MouseEvent) => void handleMockSignIn(event, next)
      : undefined,
  });

  return (
    <div className="grid gap-2.5">
      <a {...linkProps('github')} className={buttonClasses('primary')}>
        <CodeXml className="h-4.5 w-4.5" aria-hidden="true" />
        Continue with GitHub
      </a>
      <a
        {...linkProps('google')}
        className={buttonClasses('secondary', 'md', 'bg-white')}
      >
        <CircleUserRound className="h-4.5 w-4.5" aria-hidden="true" />
        Continue with Google
      </a>
    </div>
  );
}
