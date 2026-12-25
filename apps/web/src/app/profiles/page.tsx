'use client';

import { Suspense, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AVATAR_KEYS, MAX_PROFILES_PER_ACCOUNT, type Profile } from '@ott/shared';
import { api, ApiError } from '@/lib/api';
import { useSession } from '@/lib/session';
import { AVATAR_GRADIENTS, cn } from '@/lib/format';
import { AuthGate } from '@/components/AuthGate';
import { PencilIcon, PlusIcon, TrashIcon } from '@/components/icons';
import { Button, inputClass } from '@/projection/ui';

export default function ProfilesPage() {
  return (
    <AuthGate requireProfile={false}>
      <Suspense fallback={null}>
        <ProfilePicker />
      </Suspense>
    </AuthGate>
  );
}

function ProfilePicker() {
  const router = useRouter();
  const params = useSearchParams();
  const client = useQueryClient();
  const { selectProfile, signOut } = useSession();

  const [managing, setManaging] = useState(false);
  const [creating, setCreating] = useState(false);
  const [name, setName] = useState('');
  const [avatarKey, setAvatarKey] = useState<string>('blue');
  const [isKids, setIsKids] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { data: profiles, isLoading } = useQuery({
    queryKey: ['profiles'],
    queryFn: () => api<Profile[]>('/profiles'),
  });

  const create = useMutation({
    mutationFn: () => api<Profile>('/profiles', { method: 'POST', body: { name, avatarKey, isKids } }),
    onSuccess: () => {
      setCreating(false);
      setName('');
      setIsKids(false);
      setError(null);
      void client.invalidateQueries({ queryKey: ['profiles'] });
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not create profile'),
  });

  const remove = useMutation({
    mutationFn: (id: string) => api<void>(`/profiles/${id}`, { method: 'DELETE' }),
    onSuccess: () => void client.invalidateQueries({ queryKey: ['profiles'] }),
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not delete profile'),
  });

  const choose = async (profile: Profile) => {
    await selectProfile(profile);
    router.replace(params.get('next') || '/');
  };

  if (isLoading) {
    return (
      <main className="grid h-dvh place-items-center bg-night">
        <div className="h-10 w-10 animate-spin rounded-full border-4 border-bone/15 border-t-brass-hot" />
      </main>
    );
  }

  const canAdd = (profiles?.length ?? 0) < MAX_PROFILES_PER_ACCOUNT;

  return (
    <main className="grid min-h-dvh place-items-center bg-night px-4 py-16 font-projection text-bone">
      <div className="w-full max-w-3xl animate-fade-in text-center">
        <h1 className="mb-10 text-3xl font-medium tracking-[-0.025em] md:text-5xl">Who&apos;s watching?</h1>

        {error && (
          <p role="alert" className="mx-auto mb-6 max-w-md rounded-xl bg-signal-bad/10 px-3 py-2 text-sm text-signal-bad">
            {error}
          </p>
        )}

        <ul className="flex flex-wrap items-start justify-center gap-6 md:gap-8">
          {profiles?.map((profile) => (
            <li key={profile.id} className="group relative">
              <button
                onClick={() => (managing ? undefined : void choose(profile))}
                className="flex w-24 flex-col items-center gap-3 md:w-32"
              >
                <span
                  className={cn(
                    'grid aspect-square w-full place-items-center rounded-3xl bg-gradient-to-br text-3xl font-bold ring-white/0 transition-all duration-200 group-hover:ring-4 md:text-4xl',
                    AVATAR_GRADIENTS[profile.avatarKey] ?? AVATAR_GRADIENTS.red,
                    managing && 'opacity-50',
                  )}
                >
                  {profile.name.charAt(0).toUpperCase()}
                </span>
                <span className="flex items-center gap-1.5 truncate text-sm text-ash group-hover:text-bone">
                  {profile.name}
                  {profile.isKids && <span className="rounded-full bg-bone/15 px-1.5 text-[0.625rem]">Kids</span>}
                </span>
              </button>

              {managing && (
                <button
                  onClick={() => remove.mutate(profile.id)}
                  aria-label={`Delete ${profile.name}`}
                  className="absolute -right-2 -top-2 grid size-10 place-items-center rounded-full bg-signal-bad text-night"
                >
                  <TrashIcon className="h-4 w-4" />
                </button>
              )}
            </li>
          ))}

          {canAdd && !creating && (
            <li>
              <button onClick={() => setCreating(true)} className="flex w-24 flex-col items-center gap-3 md:w-32">
                <span className="grid aspect-square w-full place-items-center rounded-3xl bg-bone/10 text-ash transition hover:bg-bone/20 hover:text-bone">
                  <PlusIcon className="h-8 w-8" />
                </span>
                <span className="text-sm text-ash">Add profile</span>
              </button>
            </li>
          )}
        </ul>

        {creating && (
          <div className="mx-auto mt-10 max-w-sm space-y-4 rounded-2xl bg-night-2 p-6 text-left">
            <h2 className="font-semibold">New profile</h2>
            <input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Name"
              maxLength={24}
              className={inputClass}
            />

            <div className="flex flex-wrap gap-2">
              {AVATAR_KEYS.map((key) => (
                <button
                  key={key}
                  onClick={() => setAvatarKey(key)}
                  aria-label={key}
                  className={cn(
                    'size-10 rounded-full bg-gradient-to-br transition',
                    AVATAR_GRADIENTS[key],
                    avatarKey === key ? 'ring-2 ring-white' : 'opacity-60 hover:opacity-100',
                  )}
                />
              ))}
            </div>

            <label className="flex min-h-11 items-center gap-2 text-sm text-ash">
              <input type="checkbox" checked={isKids} onChange={(e) => setIsKids(e.target.checked)} />
              Kids profile
            </label>

            <div className="flex gap-2">
              <Button className="flex-1" onClick={() => create.mutate()} disabled={!name.trim() || create.isPending}>
                Create
              </Button>
              <Button variant="quiet" onClick={() => { setCreating(false); setError(null); }}>
                Cancel
              </Button>
            </div>
          </div>
        )}

        <div className="mt-12 flex items-center justify-center gap-3">
          <Button variant="quiet" onClick={() => setManaging((v) => !v)}>
            <PencilIcon className="h-4 w-4" />
            {managing ? 'Done' : 'Manage profiles'}
          </Button>
          <Button variant="ghost" className="border-0" onClick={() => void signOut()}>
            Sign out
          </Button>
        </div>
      </div>
    </main>
  );
}
