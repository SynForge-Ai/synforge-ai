const steps = ['Setup', 'Briefing', 'Workspace'] as const;

export type SetupStep = (typeof steps)[number];

export function SetupSteps({ current }: { current: SetupStep }) {
  return (
    <ol aria-label="Setup progress" className="flex items-center gap-1 text-[13px]">
      {steps.map((step, index) => (
        <li
          key={step}
          aria-current={step === current ? 'step' : undefined}
          className={`rounded-full px-3 py-1 font-medium transition-colors ${
            step === current ? 'bg-slate-100 text-slate-900' : 'text-slate-600'
          }`}
        >
          {index + 1}. {step}
        </li>
      ))}
    </ol>
  );
}
