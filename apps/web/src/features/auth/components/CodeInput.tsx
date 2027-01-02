export const CODE_LENGTH = 6;

export interface CodeInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  onComplete: (value: string) => void;
  disabled?: boolean;
  invalid?: boolean;
  describedBy?: string;
}

/** One real input, so paste, autofill and screen readers work; the boxes are visual. */
export function CodeInput({
  id,
  value,
  onChange,
  onComplete,
  disabled = false,
  invalid = false,
  describedBy,
}: CodeInputProps) {
  function handleChange(raw: string) {
    const digits = raw.replace(/\D/g, '').slice(0, CODE_LENGTH);
    onChange(digits);
    if (digits.length === CODE_LENGTH && digits !== value) onComplete(digits);
  }

  return (
    <div className="group relative">
      <input
        id={id}
        value={value}
        onChange={(event) => handleChange(event.target.value)}
        readOnly={disabled}
        aria-invalid={invalid || undefined}
        aria-describedby={describedBy}
        inputMode="numeric"
        autoComplete="one-time-code"
        className="absolute inset-0 z-10 h-full w-full cursor-text opacity-0"
      />
      <div aria-hidden="true" className="grid grid-cols-6 gap-2">
        {Array.from({ length: CODE_LENGTH }, (_, index) => {
          const isNext = index === Math.min(value.length, CODE_LENGTH - 1);
          return (
            <span
              key={index}
              className={`grid h-13 place-items-center rounded-xl border bg-slate-100 font-display text-xl font-medium transition-colors ${
                invalid
                  ? 'border-red-400'
                  : value[index]
                    ? 'border-slate-500 bg-white'
                    : 'border-slate-300'
              } ${isNext ? 'group-focus-within:border-indigo-600 group-focus-within:ring-2 group-focus-within:ring-indigo-200' : ''}`}
            >
              {value[index] ?? ''}
            </span>
          );
        })}
      </div>
    </div>
  );
}
