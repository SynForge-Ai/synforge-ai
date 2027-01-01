import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router-dom';
import '../index.css';
import { AppProviders } from './providers';
import { createAppRouter } from './router';

async function enableMocks() {
  if (import.meta.env.VITE_USE_MOCKS !== 'true') return;
  const { worker } = await import('../shared/api/mocks/browser');
  const { startMockSession } = await import('../shared/api/mocks/db');
  startMockSession();
  await worker.start({ onUnhandledRequest: 'bypass' });
}

const router = createAppRouter();

void enableMocks().then(() => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <AppProviders>
        <RouterProvider router={router} />
      </AppProviders>
    </StrictMode>,
  );
});