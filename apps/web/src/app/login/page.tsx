'use client';

import Link from 'next/link';
import { Suspense, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { useSession } from '@/lib/session';
import { ApiError } from '@/lib/api';
import { GoogleSignInButton } from '@/components/GoogleSignInButton';
import { cn } from '@/lib/format';
import { BrandMark } from '@/projection/BrandMark';
import { Banner, Button, inputClass } from '@/projection/ui';

export default function LoginPage() {
  return (
    <Suspense fallback={<div className="h-dvh bg-night" />}>
      <LoginForm />
    </Suspense>
  );
}

function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { signIn, signUp } = useSession();

  const [mode, setMode] = useState<'signin' | 'signup'>('signin');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      if (mode === 'signin') await signIn(email, password);
      else await signUp(name, email, password);
      // Always land on the profile gate; the browse pages need a scoped token.
      router.replace(`/profiles?next=${encodeURIComponent(params.get('next') ?? '/')}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  };

  const signingIn = mode === 'signin';

  return (
    <main className="grid min-h-dvh place-items-center bg-night px-6 py-10 font-projection text-bone">
      <div className="flex w-full max-w-sm flex-col gap-4">
        <h1 className="flex flex-col items-center gap-3 text-center">
          <BrandMark />
          <span className="text-sm font-normal text-ash">
            {signingIn ? 'Sign in to keep watching.' : 'Create an account to start watching.'}
          </span>
        </h1>

        <form onSubmit={submit} className="flex flex-col gap-3">
          {!signingIn && (
            <Field label="Name" value={name} onChange={setName} autoComplete="name" required minLength={1} />
          )}
          <Field label="Email" type="email" value={email} onChange={setEmail} autoComplete="email" required />
          <Field
            label="Password"
            type="password"
            value={password}
            onChange={setPassword}
            autoComplete={signingIn ? 'current-password' : 'new-password'}
            required
            minLength={8}
          />

          {error && <Banner tone="bad">{error}</Banner>}

          <Button type="submit" disabled={busy} className="min-h-12 w-full">
            {busy ? 'Please wait…' : signingIn ? 'Sign in' : 'Create account'}
          </Button>
        </form>

        <Link href="/login/qr" className="contents">
          <Button variant="quiet" className="min-h-12 w-full">
            Sign in with QR code
          </Button>
        </Link>

        <GoogleSignInButton
          onSuccess={() => router.replace(`/profiles?next=${encodeURIComponent(params.get('next') ?? '/')}`)}
          onError={setError}
        />

        <p className="text-center text-sm text-ash">
          {signingIn ? 'New here?' : 'Already have an account?'}{' '}
          <button
            onClick={() => {
              setMode(signingIn ? 'signup' : 'signin');
              setError(null);
            }}
            className="focus-brass py-2 font-medium text-bone"
          >
            {signingIn ? 'Create an account' : 'Sign in'}
          </button>
        </p>
      </div>
    </main>
  );
}

function Field({
  label,
  value,
  onChange,
  type = 'text',
  ...rest
}: Omit<React.InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange' | 'type'> & {
  label: string;
  value: string;
  onChange: (value: string) => void;
  type?: string;
}) {
  return (
    <label className="block">
      <span className="sr-only">{label}</span>
      <input
        {...rest}
        type={type}
        value={value}
        placeholder={label}
        onChange={(e) => onChange(e.target.value)}
        className={cn(inputClass, 'min-h-12')}
      />
    </label>
  );
}
