import { CloudOff, TriangleAlert } from 'lucide-react';
import { mapApiError } from '../api/client';
import { Button } from './Button';

export interface ErrorStateProps {
  title: string;
  error: unknown;
  onRetry?: () => void;
  isRetrying?: boolean;
  className?: string;
}

export function ErrorState({
  title,
  error,
  onRetry,
  isRetrying = false,
  className = '',
}: ErrorStateProps) {
  const apiError = mapApiError(error);
  const Icon = apiError.code === 'NETWORK_ERROR' ? CloudOff : TriangleAlert;

  return (
    <div
      role="alert"
      className={`flex flex-col items-center rounded-2xl border border-slate-200 bg-white px-6 py-10 text-center ${className}`.trim()}
    >
      <Icon className="h-6 w-6 text-red-700" aria-hidden="true" />
      <h2 className="mt-3 font-display text-lg font-medium text-slate-900">
        {title}
      </h2>
      <p className="mt-1 max-w-md text-sm text-slate-600">{apiError.message}</p>
      {apiError.requestId && (
        <p className="mt-2 font-mono text-xs break-all text-slate-600">
          Request {apiError.requestId}
        </p>
      )}
      {onRetry && (
        <Button
          variant="secondary"
          className="mt-5"
          isLoading={isRetrying}
          onClick={onRetry}
        >
          Try again
        </Button>
      )}
    </div>
  );
}
