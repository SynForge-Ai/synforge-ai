import { useOnline } from '../lib/useOnline';

export function OfflineBanner() {
  const online = useOnline();
  return (
    <div role="status">
      {!online && (
        <p className="bg-amber-100 px-4 py-2 text-center text-sm font-medium text-amber-900">
          You are offline. What you see may be out of date.
        </p>
      )}
    </div>
  );
}
