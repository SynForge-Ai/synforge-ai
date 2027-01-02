import { useState, type ReactNode } from 'react';
import {
  MutationCache,
  QueryCache,
  QueryClient,
  QueryClientProvider,
} from '@tanstack/react-query';
import { meQueryKey } from '../features/auth/hooks';
import { isApiClientError } from '../shared/api/client';

interface AppProvidersProps {
  children: ReactNode;
}

function createQueryClient() {
  // A 401 from any signed-in request means the session ended. Asking `/me`
  // again lets RequireAuth send the person to sign-in and back.
  function checkSession(error: unknown) {
    if (!isApiClientError(error) || error.status !== 401) return;
    if (client.getQueryData(meQueryKey)) {
      void client.invalidateQueries({ queryKey: meQueryKey });
    }
  }

  const client: QueryClient = new QueryClient({
    queryCache: new QueryCache({
      onError: (error, query) => {
        if (query.queryKey[0] !== meQueryKey[0]) checkSession(error);
      },
    }),
    mutationCache: new MutationCache({ onError: checkSession }),
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        // A request the server refused will be refused again.
        retry: (failures, error) =>
          failures < 1 &&
          !(isApiClientError(error) && error.status >= 400 && error.status < 500),
      },
    },
  });
  return client;
}

export function AppProviders({ children }: AppProvidersProps) {
  const [queryClient] = useState(createQueryClient);

  return (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
}
