import { useEffect, useRef, useState } from 'react';
import { Button, InlineError } from '../../../shared/ui';
import type { OnboardingUpdate } from '../api';
import { questions, toUpdate, type Answers } from '../questions';

export interface OnboardingWizardProps {
  isSaving: boolean;
  error: string | null;
  onFinish: (update: OnboardingUpdate) => void;
}

export function OnboardingWizard({
  isSaving,
  error,
  onFinish,
}: OnboardingWizardProps) {
  const [step, setStep] = useState(0);
  const [answers, setAnswers] = useState<Answers>({});
  const headingRef = useRef<HTMLHeadingElement>(null);
  const question = questions[step];
  const isLast = step === questions.length - 1;

  // Move focus with the question, but not on first load.
  const shownStep = useRef(step);
  useEffect(() => {
    if (shownStep.current === step) return;
    shownStep.current = step;
    headingRef.current?.focus();
  }, [step]);

  function advance(nextAnswers: Answers) {
    setAnswers(nextAnswers);
    if (isLast) onFinish(toUpdate(nextAnswers));
    else setStep(step + 1);
  }

  function skipQuestion() {
    const rest = { ...answers };
    delete rest[question.key];
    advance(rest);
  }

  return (
    <div className="grid gap-5">
      <div className="grid gap-2">
        <p className="text-sm text-slate-600">
          Question {step + 1} of {questions.length}
        </p>
        <div aria-hidden="true" className="h-1.5 rounded-full bg-slate-200">
          <div
            className="h-full origin-left rounded-full bg-indigo-600 transition-transform duration-500"
            style={{ transform: `scaleX(${(step + 1) / questions.length})` }}
          />
        </div>
      </div>

      <fieldset key={question.key} disabled={isSaving} className="sf-slide">
        <legend className="contents">
          <h2
            ref={headingRef}
            tabIndex={-1}
            className="font-display text-[22px] font-medium outline-none"
          >
            {question.title}
          </h2>
        </legend>
        <p className="mt-1 text-sm text-slate-600">{question.help}</p>
        <div className="mt-4 grid gap-2 sm:grid-cols-2">
          {question.options.map(({ value, label }) => (
            <label
              key={value}
              className="flex min-h-12 cursor-pointer items-center gap-3 rounded-xl border border-slate-200 px-4 text-sm transition-colors hover:border-slate-400 has-checked:border-slate-700 has-checked:bg-slate-100"
            >
              <input
                type="radio"
                name={question.key}
                value={value}
                checked={answers[question.key] === value}
                onChange={() =>
                  setAnswers({ ...answers, [question.key]: value })
                }
                className="h-4.5 w-4.5 accent-zinc-950"
              />
              {label}
            </label>
          ))}
        </div>
      </fieldset>

      {error && <InlineError>{error}</InlineError>}

      <div className="flex flex-wrap items-center gap-2">
        {step > 0 && (
          <Button
            variant="ghost"
            disabled={isSaving}
            onClick={() => setStep(step - 1)}
          >
            Back
          </Button>
        )}
        <div className="ml-auto flex flex-wrap gap-2">
          <Button
            variant="secondary"
            disabled={isSaving}
            onClick={skipQuestion}
          >
            Skip this question
          </Button>
          <Button
            disabled={!answers[question.key]}
            isLoading={isSaving}
            onClick={() => advance(answers)}
          >
            {isLast ? 'Finish' : 'Next'}
          </Button>
        </div>
      </div>
    </div>
  );
}
