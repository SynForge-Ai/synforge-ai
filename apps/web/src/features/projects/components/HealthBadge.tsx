import { Ban, CircleCheck, CircleDashed, TriangleAlert } from 'lucide-react';
import { StatusBadge, type StatusTone } from '../../../shared/ui';
import type { ProjectHealth } from '../api';

const healthMeta: Record<
  ProjectHealth,
  { label: string; tone: StatusTone; Icon: typeof Ban }
> = {
  ready: { label: 'Ready', tone: 'success', Icon: CircleCheck },
  limited: { label: 'Limited', tone: 'warning', Icon: TriangleAlert },
  blocked: { label: 'Blocked', tone: 'danger', Icon: Ban },
  unknown: { label: 'Not checked yet', tone: 'neutral', Icon: CircleDashed },
};

export function HealthBadge({ health }: { health: ProjectHealth }) {
  const { label, tone, Icon } = healthMeta[health];
  return (
    <StatusBadge
      label={label}
      tone={tone}
      icon={<Icon className="h-3.5 w-3.5" />}
    />
  );
}
