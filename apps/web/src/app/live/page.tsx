'use client';

import Link from 'next/link';
import { MediaRow } from '@/projection/MediaRow';
import { useEffect, useMemo, useState } from 'react';
import Image from 'next/image';
import { useQuery } from '@tanstack/react-query';
import type { ChannelGroup, Guide } from '@ott/shared';
import { api } from '@/lib/api';
import { formatTime } from '@/lib/format';
import { TvIcon } from '@/components/icons';
import { LiveCard } from '@/projection/cards';
import { TabBar, TopNav } from '@/projection/shell';
import { Button, Chip, LiveDot, LocalTime, SectionHead, useMounted } from '@/projection/ui';

const GUIDE_HOURS = 4;
const PIXELS_PER_MINUTE = 6;
/** Matches the guide's channel column — `w-40`. */
const CHANNEL_COL_WIDTH = 160;

export default function LivePage() {
  return <LiveView />;
}

function LiveView() {
  const [tab, setTab] = useState<'channels' | 'guide'>('channels');

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <main className="px-4 pt-4 md:px-12">
        <div className="mb-5 flex flex-wrap items-center gap-4">
          <h1 className="text-[2rem] leading-tight font-medium tracking-[-0.025em]">Live TV</h1>
          <div className="ml-auto flex gap-1.5">
            <Chip on={tab === 'channels'} onClick={() => setTab('channels')}>
              Channels
            </Chip>
            <Chip on={tab === 'guide'} onClick={() => setTab('guide')}>
              Guide
            </Chip>
          </div>
        </div>

        {tab === 'channels' ? <ChannelGrid /> : <GuideGrid />}
      </main>

      <TabBar />
    </div>
  );
}

function ChannelGrid() {
  const { data, isLoading } = useQuery({
    queryKey: ['channels'],
    queryFn: () => api<ChannelGroup[]>('/channels'),
  });
  const [category, setCategory] = useState<string | null>(null);

  if (isLoading) {
    return (
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
        {Array.from({ length: 8 }).map((_, i) => (
          <div key={i} className="aspect-video animate-pulse rounded-[10px] bg-night-2" />
        ))}
      </div>
    );
  }

  if (!data?.length) {
    return <EmptyState message="No channels published yet. Add one from the admin area." />;
  }

  // Something with a programme listed makes the better showcase.
  const all = data.flatMap((group) => group.channels);
  const featured = all.find((channel) => channel.now) ?? all[0];
  const groups = category ? data.filter((group) => group.category === category) : data;

  return (
    <div className="flex flex-col gap-6">
      {featured && !category && (
        <Link
          href={`/watch/channel/${featured.id}`}
          className="focus-brass group relative flex h-[clamp(220px,34svh,560px)] items-end overflow-hidden rounded-2xl bg-night-3 no-underline"
        >
          {featured.logoUrl && (
            <Image
              src={featured.logoUrl}
              alt=""
              fill
              priority
              sizes="100vw"
              className="object-cover transition-transform duration-500 ease-lamp group-hover:scale-[1.02] motion-reduce:transform-none"
            />
          )}
          <span className="absolute inset-0 bg-gradient-to-t from-night via-night/40 to-transparent" />
          <span className="relative flex w-full flex-wrap items-end justify-between gap-4 p-5 md:p-8">
            <span className="min-w-0">
              <span className="flex items-center gap-2 text-xs text-brass-hot">
                <LiveDot />
                On air
              </span>
              <strong className="mt-1 block truncate text-3xl font-medium tracking-[-0.025em]">{featured.name}</strong>
              <span className="block truncate text-sm text-[#b8afa3]">
                {featured.now ? (
                  <>
                    {featured.now.title}, until <LocalTime iso={featured.now.endsAt} />
                  </>
                ) : (
                  featured.category
                )}
              </span>
            </span>
            <Button>Watch live</Button>
          </span>
        </Link>
      )}

      {data.length > 1 && (
        <div className="no-scrollbar flex gap-1.5 overflow-x-auto py-1">
          <Chip on={category === null} onClick={() => setCategory(null)}>
            All
          </Chip>
          {data.map((group) => (
            <Chip key={group.category} on={category === group.category} onClick={() => setCategory(group.category)}>
              {group.category}
            </Chip>
          ))}
        </div>
      )}

      {/* One grid, not a section per category: with a channel or two each, headed rows are mostly gaps. */}
      <section className="flex flex-col gap-3">
        <SectionHead title={category ?? 'All channels'} />
        <div className="md:hidden">
          {groups
            .flatMap((group) => group.channels)
            .map((channel) => (
              <MediaRow
                key={channel.id}
                href={`/watch/channel/${channel.id}`}
                image={channel.logoUrl}
                title={channel.name}
                detail={channel.now?.title ?? channel.category}
                aside="▶"
              />
            ))}
        </div>
        <div className="hidden grid-cols-3 gap-3 md:grid lg:grid-cols-4 xl:grid-cols-5">
          {groups
            .flatMap((group) => group.channels)
            .map((channel) => (
              <LiveCard
                key={channel.id}
                name={channel.name}
                logoUrl={channel.logoUrl}
                now={channel.now}
                href={`/watch/channel/${channel.id}`}
                className="w-full md:w-full"
              />
            ))}
        </div>
      </section>
    </div>
  );
}

function GuideGrid() {
  const { data, isLoading } = useQuery({
    queryKey: ['guide'],
    queryFn: () => api<Guide>(`/channels/guide?hours=${GUIDE_HOURS}`),
  });

  const mounted = useMounted();
  // Ticks so the now-line stays honest while someone sits on the guide.
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30_000);
    return () => clearInterval(timer);
  }, []);

  const timeMarkers = useMemo(() => {
    if (!data) return [];
    const start = new Date(data.from);
    start.setMinutes(start.getMinutes() < 30 ? 0 : 30, 0, 0);
    return Array.from({ length: GUIDE_HOURS * 2 }, (_, i) => new Date(start.getTime() + i * 1800_000));
  }, [data]);

  if (isLoading) return <div className="h-96 animate-pulse rounded-2xl bg-night-2" />;
  if (!data?.rows.length) return <EmptyState message="No channels published yet." />;

  const windowStart = new Date(data.from).getTime();
  const windowEnd = new Date(data.to).getTime();
  const offsetFor = (iso: string) => ((new Date(iso).getTime() - windowStart) / 60_000) * PIXELS_PER_MINUTE;
  const widthFor = (from: string, to: string) =>
    ((new Date(to).getTime() - new Date(from).getTime()) / 60_000) * PIXELS_PER_MINUTE;
  const showNowLine = mounted && now >= windowStart && now <= windowEnd;
  const nowOffset = ((now - windowStart) / 60_000) * PIXELS_PER_MINUTE;

  return (
    <div className="no-scrollbar overflow-x-auto rounded-2xl border border-hairline">
      <div className="relative min-w-max">
        <div className="sticky top-0 z-10 flex bg-night">
          <div className="sticky left-0 z-30 w-40 shrink-0 bg-night px-3 py-2 text-xs text-ash">Channel</div>
          <div className="relative h-9" style={{ width: GUIDE_HOURS * 60 * PIXELS_PER_MINUTE }}>
            {timeMarkers.map((marker) => (
              <span
                key={marker.toISOString()}
                className="absolute top-2.5 text-xs text-ash tabular-nums"
                style={{ left: offsetFor(marker.toISOString()) + 4 }}
              >
                {formatTime(marker.toISOString())}
              </span>
            ))}
          </div>
        </div>

        {data.rows.map((row) => (
          <div key={row.channel.id} className="flex border-t border-hairline">
            <Link
              href={`/watch/channel/${row.channel.id}`}
              className="focus-brass sticky left-0 z-10 flex w-40 shrink-0 items-center gap-2 bg-night px-3 py-3 transition hover:bg-night-3"
            >
              <span className="truncate text-sm font-medium">{row.channel.name}</span>
            </Link>

            <div className="relative h-16" style={{ width: GUIDE_HOURS * 60 * PIXELS_PER_MINUTE }}>
              {row.programmes.length === 0 && (
                <span className="absolute top-1/2 left-3 -translate-y-1/2 text-xs text-ash-dim">No guide data</span>
              )}
              {row.programmes.map((programme) => (
                <div
                  key={programme.id}
                  title={programme.description}
                  className="absolute top-1.5 h-13 overflow-hidden rounded-[10px] bg-night-3 px-2.5 py-1.5"
                  style={{
                    left: Math.max(0, offsetFor(programme.startsAt)),
                    width: Math.max(40, widthFor(programme.startsAt, programme.endsAt) - 4),
                  }}
                >
                  <p className="truncate text-xs font-medium">{programme.title}</p>
                  <p className="truncate text-[0.6875rem] text-ash">{formatTime(programme.startsAt)}</p>
                </div>
              ))}
            </div>
          </div>
        ))}

        {showNowLine && (
          <div
            aria-hidden
            className="motion-lamp pointer-events-none absolute top-9 bottom-0 z-20 w-px bg-brass-hot"
            style={{ left: CHANNEL_COL_WIDTH + nowOffset }}
          >
            <span className="absolute -top-1.5 -left-[3px] size-[7px] rounded-full bg-brass-hot" />
          </div>
        )}
      </div>
    </div>
  );
}

function EmptyState({ message }: { message: string }) {
  return (
    <div className="grid place-items-center rounded-2xl bg-night-2 py-24 text-center">
      <div>
        <TvIcon className="mx-auto mb-3 h-10 w-10 text-ash-dim" />
        <p className="text-sm text-ash">{message}</p>
      </div>
    </div>
  );
}
