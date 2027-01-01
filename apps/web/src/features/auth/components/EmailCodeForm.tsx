import { useEffect, useState, type FormEvent } from 'react';
import { z } from 'zod';
import { Button, InlineError } from '../../../shared/ui';
import { useRequestEmailCode, useVerifyEmailCode } from '../hooks';
import { requestCodeError, verifyCodeError } from '../messages';
import { CODE_LENGTH, CodeInput } from './CodeInput';

const emailSchema = z.email().max(320);
const RESEND_SECONDS = 30;

export function EmailCodeForm({ onSignedIn }: { onSignedIn: () => void }) {
  const [email, setEmail] = useState('');
  const [emailError, setEmailError] = useState<string | null>(null);
  const [sentTo, setSentTo] = useState<string | null>(null);
  const [code, setCode] = useState('');
  const [wait, setWait] = useState(0);
  const requestCode = useRequestEmailCode();
  const verifyCode = useVerifyEmailCode();

  const isWaiting = wait > 0;
  useEffect(() => {
    if (!isWaiting) return;
    const timer = window.setInterval(
      () => setWait((seconds) => Math.max(0, seconds - 1)),
      1000,
    );
    return () => window.clearInterval(timer);
  }, [isWaiting]);

  function sendCode(address: string) {
    requestCode.mutate(
      { email: address },
      {
        onSuccess: () => {
          setSentTo(address);
          setCode('');
          setWait(RESEND_SECONDS);
          verifyCode.reset();
        },
      },
    );
  }

  function submitEmail(event: FormEvent) {
    event.preventDefault();
    const parsed = emailSchema.safeParse(email.trim());
    if (!parsed.success) {
      setEmailError('Enter a valid email address.');
      return;
    }
    setEmailError(null);
    sendCode(parsed.data);
  }

  function submitCode(value: string) {
    if (!sentTo || verifyCode.isPending) return;
    verifyCode.mutate(
      { email: sentTo, code: value },
      { onSuccess: onSignedIn, onError: () => setCode('') },
    );
  }

  if (!sentTo) {
    const error =
      emailError ??
      (requestCode.isError ? requestCodeError(requestCode.error) : null);
    return (
      <form onSubmit={submitEmail} noValidate className="grid gap-3">
        <label htmlFor="signin-email" className="text-sm">
          Work email
        </label>
        <input
          id="signin-email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          aria-invalid={Boolean(error) || undefined}
          aria-describedby={error ? 'signin-email-error' : undefined}
          className="min-h-11 w-full rounded-xl border border-slate-300 bg-slate-100 px-3.5 text-base focus-visible:outline-2 focus-visible:outline-indigo-600"
        />
        {error && <InlineError id="signin-email-error">{error}</InlineError>}
        <Button
          type="submit"
          variant="secondary"
          isLoading={requestCode.isPending}
        >
          Send 6-digit login code
        </Button>
      </form>
    );
  }

  const error = verifyCode.isError
    ? verifyCodeError(verifyCode.error)
    : requestCode.isError
      ? requestCodeError(requestCode.error)
      : null;

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        if (code.length === CODE_LENGTH) submitCode(code);
      }}
      className="sf-pop grid gap-3"
    >
      <p className="text-sm text-slate-600">
        If <span className="font-medium break-all text-slate-900">{sentTo}</span>{' '}
        can receive email, a code is on its way.
      </p>
      <label htmlFor="signin-code" className="text-sm">
        6-digit code
      </label>
      <CodeInput
        id="signin-code"
        value={code}
        onChange={setCode}
        onComplete={submitCode}
        disabled={verifyCode.isPending}
        invalid={verifyCode.isError}
        describedBy={error ? 'signin-code-error' : undefined}
      />
      {error && <InlineError id="signin-code-error">{error}</InlineError>}
      <Button
        type="submit"
        disabled={code.length < CODE_LENGTH}
        isLoading={verifyCode.isPending}
      >
        Sign in
      </Button>
      <div className="flex flex-wrap justify-between gap-2">
        <Button
          variant="ghost"
          size="sm"
          onClick={() => {
            setSentTo(null);
            setCode('');
            requestCode.reset();
            verifyCode.reset();
          }}
        >
          Use another email
        </Button>
        <Button
          variant="ghost"
          size="sm"
          disabled={isWaiting}
          isLoading={requestCode.isPending}
          onClick={() => sendCode(sentTo)}
        >
          {isWaiting ? `Send again in ${wait} s` : 'Send a new code'}
        </Button>
      </div>
    </form>
  );
}
