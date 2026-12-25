'use client';

import { useMemo } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import type { Channel, ContinueItem, HomeResponse, Rail, TitleCard } from '@ott/shared';
import { api } from '@/lib/api';
import { resumeLabel } from '@/lib/resume-label';
import { useSession } from '@/lib/session';
import { useLocalContinueWatching } from '@/lib/use-local-continue-watching';
import { useWatchlist } from '@/lib/use-watchlist';
import { FeatureFrame, FeatureFrameSkeleton } from '@/projection/FeatureFrame';
import { FocusRail } from '@/projection/FocusRail';
import { RailRow, RailRowSkeleton } from '@/projection/RailRow';
import { OnAirStrip, TabBar, TopNav } from '@/projection/shell';

export default function HomePage() {
  return <Home />;
}

function Home() {
  const { profile } = useSession();
  const client = useQueryClient();

  // Both /home and /channels are public — no login needed to browse or
  // watch. profile is only in the key so switching profiles (still possible
  // for a logged-in admin) never shows the previous one's rows.
  const { data, isLoading, error } = useQuery({
    queryKey: ['home', profile?.id],
    queryFn: () => api<HomeResponse>('/home'),
  });

  // Signed-in progress is already spliced into `data.rails` server-side
  // (RailsService.home). An anonymous viewer has no profile for the server
  // to scope that to, so it's rebuilt here from localStorage instead —
  // disabled entirely once signed in, so the two are never both showing.
  const localContinueItems = useLocalContinueWatching(!profile);
  const rails = useMemo<Rail[]>(() => {
    if (!data) return [];
    if (localContinueItems.length === 0) return data.rails;
    return [
      {
        kind: 'continue',
        id: 'continue-local',
        title: 'Carry on watching',
        meta: `${localContinueItems.length} in progress`,
        continueItems: localContinueItems,
      },
      ...data.rails,
    ];
  }, [data, localContinueItems]);

  // The on-air strip is its own query: it changes on the hour, while the rest
  // of home is cached for five minutes.
  const { data: channels } = useQuery({
    queryKey: ['channels-onair'],
    queryFn: async () => {
      const groups = await api<{ category: string; channels: Channel[] }[]>('/channels');
      return groups.flatMap((g) => g.channels);
    },
    staleTime: 60_000,
  });

  // Something half-watched beats a recommendation for the top of the page.
  const resume = rails.find((rail) => rail.kind === 'continue')?.continueItems?.[0];
  // It is in the hero, so its shelf lists only the others.
  const shelves = rails.map((rail) =>
    resume && rail.kind === 'continue' ? { ...rail, continueItems: rail.continueItems?.slice(1) } : rail,
  );
  // The first shelf of titles is the focus rail and leads the page, so it is on
  // the first screen; everything else follows in the server's order, as posters.
  const focus = shelves.find((rail) => rail.kind !== 'continue' && rail.titles?.length);
  const featured = resume?.title ?? data?.billboard;

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      {isLoading || !data ? (
        <>
          <FeatureFrameSkeleton />
          <RailRowSkeleton />
          <RailRowSkeleton />
        </>
      ) : error ? (
        <main className="grid min-h-dvh place-items-center px-6 text-center">
          <div className="flex flex-col gap-2">
            <h1 className="text-xl font-semibold">We couldn&apos;t load your home page</h1>
            <p className="text-sm text-ash">Check that the API is running, then refresh.</p>
          </div>
        </main>
      ) : (
        <main>
          {featured ? (
            <Hero
              key={featured.id}
              title={featured}
              resume={resume}
              onSaved={() => client.invalidateQueries({ queryKey: ['home'] })}
            />
          ) : (
            <section className="grid min-h-[40vh] place-items-center px-6 pt-28 text-center">
              <div className="flex flex-col gap-2">
                <h1 className="text-2xl font-semibold">Nothing published yet</h1>
                <p className="text-sm text-ash">
                  Add titles and channels from the admin area and they will appear here.
                </p>
              </div>
            </section>
          )}

          {channels && channels.length > 0 && <OnAirStrip channels={channels} />}

          {/* On a phone the big open card would fill the screen: every shelf is a poster row there. */}
          <div className="hidden md:block">
            {focus && <FocusRail rail={focus} />}
            {shelves
              .filter((rail) => rail !== focus)
              .map((rail) => (
                <RailRow key={rail.id} rail={rail} />
              ))}
          </div>
          <div className="md:hidden">
            {shelves.map((rail) => (
              <RailRow key={rail.id} rail={rail} />
            ))}
          </div>
        </main>
      )}

      <TabBar />
    </div>
  );
}

/** Wraps the hero so the list button can own the watchlist mutation. */
function Hero({ title, resume, onSaved }: { title: TitleCard; resume?: ContinueItem; onSaved: () => void }) {
  const { inList, toggle, pending } = useWatchlist(title.id);
  const playHref = resume
    ? `/watch/${resume.kind}/${resume.id}`
    : title.type === 'SERIES'
      ? `/title/${title.slug}`
      : `/watch/movie/${title.id}`;

  return (
    <FeatureFrame
      title={title}
      eyebrow={resume ? `Continue watching · ${resumeLabel(resume)}` : undefined}
      playHref={playHref}
      playLabel={resume ? 'Resume' : 'Play'}
      saved={inList}
      onSave={pending ? undefined : () => void toggle().then(onSaved)}
    />
  );
}
