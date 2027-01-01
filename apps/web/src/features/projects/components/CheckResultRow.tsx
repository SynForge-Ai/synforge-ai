import { CircleCheck, CircleMinus, CircleX } from 'lucide-react';
import { StatusBadge, type StatusTone } from '../../../shared/ui';
import type { CheckResult } from '../api';

const resultMeta: Record<
  CheckResult,
  { label: string; tone: StatusTone; Icon: typeof CircleX }
> = {
  passed: { label: 'Passed', tone: 'success', Icon: CircleCheck },
  failed: { label: 'Failed', tone: 'danger', Icon: CircleX },
  not_run: { label: 'Not run', tone: 'neutral', Icon: CircleMinus },
};

/** A missing result is "Not run". It must never look like a pass. */
export function CheckResultRow({
  name,
  result,
}: {
  name: string;
  result: CheckResult | null;
}) {
  const { label, tone, Icon } = resultMeta[result ?? 'not_run'];
  return (
    <div className="flex items-center justify-between gap-3 rounded-xl border border-slate-200 bg-slate-100 px-4 py-3">
      <span className="font-semibold">{name}</span>
      <StatusBadge
        label={label}
        tone={tone}
        icon={<Icon className="h-3.5 w-3.5" />}
      />
    </div>
  );
}
