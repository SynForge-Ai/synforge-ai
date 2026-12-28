import { AlertTriangle, CheckCircle2, Eye } from 'lucide-react';

export type EvidenceLabel = 'proven' | 'checked' | 'not_verified';

export interface EvidenceBadgeProps {
  label: EvidenceLabel;
  reason?: string;
  className?: string;
}

const evidenceMeta: Record<
  EvidenceLabel,
  {
    text: string;
    meaning: string;
    classes: string;
    Icon: typeof CheckCircle2;
  }
> = {
  proven: {
    text: 'Proven',
    meaning: 'Evidence supports the agreed behaviour.',
    classes: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    Icon: CheckCircle2,
  },
  checked: {
    text: 'Checked',
    meaning: 'A check ran but is not complete proof.',
    classes: 'border-amber-200 bg-amber-50 text-amber-800',
    Icon: Eye,
  },
  not_verified: {
    text: 'Not verified',
    meaning: 'Not confirmed; reason required.',
    classes: 'border-red-200 bg-red-50 text-red-800',
    Icon: AlertTriangle,
  },
};

export function EvidenceBadge({
  label,
  reason,
  className = '',
}: EvidenceBadgeProps) {
  const { text, meaning, classes, Icon } = evidenceMeta[label];

  return (
    <span className={`inline-flex flex-col gap-1 ${className}`.trim()}>
      <span
        data-evidence-label={label}
        title={meaning}
        className={`inline-flex w-fit items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${classes}`}
      >
        <Icon className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        <span>{text}</span>
      </span>
      {reason && <span className="text-xs text-slate-600">{reason}</span>}
    </span>
  );
}