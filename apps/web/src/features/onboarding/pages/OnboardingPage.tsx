import { useNavigate, useSearchParams } from 'react-router-dom';
import { mapApiError } from '../../../shared/api/client';
import { DEFAULT_NEXT, safeNext } from '../../../shared/lib/safeNext';
import { Button } from '../../../shared/ui';
import type { OnboardingUpdate } from '../api';
import { OnboardingWizard } from '../components/OnboardingWizard';
import { useUpdateOnboarding } from '../hooks';

export function OnboardingPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const save = useUpdateOnboarding();
  const next = safeNext(params.get('next'));
  // Someone who opened a specific link goes there; everyone else continues setup.
  const destination = next === DEFAULT_NEXT ? '/connect/github' : next;

  function finish(update: OnboardingUpdate) {
    save.mutate(update, {
      onSuccess: () => navigate(destination, { replace: true }),
    });
  }

  return (
    <section className="sf-rise mx-auto w-full max-w-2xl rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
      <div className="mb-6 flex flex-wrap items-start justify-between gap-3">
        <h1 className="font-display text-[27px] leading-tight font-medium">
          A few quick questions
        </h1>
        <Button
          variant="ghost"
          size="sm"
          disabled={save.isPending}
          onClick={() => finish({ skip: true })}
        >
          Skip all
        </Button>
      </div>
      <OnboardingWizard
        isSaving={save.isPending}
        error={save.isError ? mapApiError(save.error).message : null}
        onFinish={finish}
      />
    </section>
  );
}
