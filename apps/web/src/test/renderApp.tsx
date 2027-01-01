import { useEffect } from 'react';
import { render } from '@testing-library/react';
import {
  MemoryRouter,
  useLocation,
  useNavigate,
  useRoutes,
} from 'react-router-dom';
import { AppProviders } from '../app/providers';
import { appRoutes } from '../app/router';

/**
 * Renders the real routes in a plain MemoryRouter. A data router
 * (createMemoryRouter) builds a Node `Request` on every navigation, which
 * rejects the AbortSignal that jsdom provides. Our routes have no loaders or
 * actions, so nothing is lost.
 */
export function renderApp(path: string) {
  const current = {
    path,
    navigate: (to: string): void => {
      throw new Error(`Not ready to navigate to ${to}`);
    },
  };

  function AppUnderTest() {
    const { pathname, search } = useLocation();
    const navigate = useNavigate();
    useEffect(() => {
      current.path = `${pathname}${search}`;
      current.navigate = (to) => void navigate(to);
    });
    return useRoutes(appRoutes);
  }

  const view = render(
    <AppProviders>
      <MemoryRouter initialEntries={[path]}>
        <AppUnderTest />
      </MemoryRouter>
    </AppProviders>,
  );

  return {
    ...view,
    currentPath: () => current.path,
    navigate: (to: string) => current.navigate(to),
  };
}
