'use client';

import Link from 'next/link';
import { useState } from 'react';
import { AuthGate } from '@/components/AuthGate';
import { PosterCard } from '@/projection/cards';
import { TabBar, TopNav } from '@/projection/shell';
import { Button, Chip } from '@/projection/ui';
import { useWatchlistQuery } from '@/lib/use-watchlist';

const KINDS = [
  { value: 'all', label: 'All' },
  { value: 'MOVIE', label: 'Movies' },
  { value: 'SERIES', label: 'Series' },
] as const;

const GRID = 'grid grid-cols-3 gap-3 sm:grid-cols-4 lg:grid-cols-6 xl:grid-cols-8';

export default function MyListPage() {
  return (
    <AuthGate>
      <MyList />
    </AuthGate>
  );
}

function MyList() {
  const { data, isLoading } = useWatchlistQuery();
  const [kind, setKind] = useState<'all' | 'MOVIE' | 'SERIES'>('all');
  const shown = data?.filter((title) => kind === 'all' || title.type === kind) ?? [];

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <main className="flex flex-col gap-4 px-4 pt-4 md:px-12">
        <h1 className="text-[2rem] leading-tight font-medium tracking-[-0.025em]">
          My list <span className="text-sm tracking-normal text-ash tabular-nums">{data?.length || ''}</span>
        </h1>

        {isLoading && (
          <div className={GRID}>
            {Array.from({ length: 16 }).map((_, i) => (
              <div key={i} className="chamfer-md aspect-[2/3] animate-pulse bg-night-2" />
            ))}
          </div>
        )}

        {!isLoading && !data?.length && (
          <div className="grid place-items-center rounded-2xl bg-night-2 py-24 text-center">
            <div className="flex flex-col items-center gap-3">
              <p className="text-sm text-ash">Nothing saved yet. Use “My list” on any title to keep it here.</p>
              <Link href="/movies">
                <Button>Browse movies</Button>
              </Link>
            </div>
          </div>
        )}

        {!isLoading && data && data.length > 0 && (
          <>
            <div className="flex gap-1.5">
              {KINDS.map((option) => (
                <Chip key={option.value} on={kind === option.value} onClick={() => setKind(option.value)}>
                  {option.label}
                </Chip>
              ))}
            </div>
            <div className={GRID}>
              {shown.map((title) => (
                <PosterCard key={title.id} title={title} className="w-full" />
              ))}
            </div>
          </>
        )}
      </main>

      <TabBar />
    </div>
  );
}
