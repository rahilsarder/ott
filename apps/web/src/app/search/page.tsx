'use client';

import Image from 'next/image';
import Link from 'next/link';
import { MediaRow } from '@/projection/MediaRow';
import { Suspense, useEffect, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import type { BrowseResponse, Channel, HomeResponse, TitleCard as TitleCardModel } from '@ott/shared';
import { SearchIcon } from '@/components/icons';
import { readRecent, withRecent, writeRecent } from '@/lib/recent-searches';
import { api } from '@/lib/api';
import { formatRating } from '@/lib/format';
import { PosterCard } from '@/projection/cards';
import { FocusRail } from '@/projection/FocusRail';
import { TabBar, TopNav } from '@/projection/shell';
import { Chip, LiveDot, LocalTime, SectionHead } from '@/projection/ui';

interface SearchResults {
  query: string;
  titles: TitleCardModel[];
  channels: Channel[];
}

type Kind = 'all' | 'MOVIE' | 'SERIES' | 'channel';

const KINDS: { value: Kind; label: string }[] = [
  { value: 'all', label: 'All' },
  { value: 'MOVIE', label: 'Movies' },
  { value: 'SERIES', label: 'Series' },
  { value: 'channel', label: 'Channels' },
];

const RAIL_RESULTS = 6;
const GRID = 'grid grid-cols-3 gap-3 sm:grid-cols-4 lg:grid-cols-6 xl:grid-cols-8';

export default function SearchPage() {
  return (
    <Suspense fallback={null}>
      <Search />
    </Suspense>
  );
}

function Search() {
  const params = useSearchParams();
  const router = useRouter();
  const initial = params.get('q') ?? '';

  const [input, setInput] = useState(initial);
  const [debounced, setDebounced] = useState(initial);

  // Debounced so typing does not fire a request per keystroke, and mirrored
  // into the URL so a result set can be shared or reloaded.
  useEffect(() => {
    const timer = setTimeout(() => {
      setDebounced(input);
      router.replace(input.trim() ? `/search?q=${encodeURIComponent(input.trim())}` : '/search', { scroll: false });
    }, 280);
    return () => clearTimeout(timer);
  }, [input, router]);

  const { data, isFetching } = useQuery({
    queryKey: ['search', debounced],
    queryFn: () => api<SearchResults>(`/search?q=${encodeURIComponent(debounced)}`),
    enabled: debounced.trim().length >= 2,
  });

  // Read after mount: localStorage does not exist during server rendering.
  const [recent, setRecent] = useState<string[]>([]);
  useEffect(() => setRecent(readRecent()), []);

  /* Saved on Enter or on following a result, not per keystroke: otherwise the
     list fills with half-typed words. */
  const remember = () => {
    const next = withRecent(readRecent(), input);
    writeRecent(next);
    setRecent(next);
  };

  const [kind, setKind] = useState<Kind>('all');
  const idle = debounced.trim().length < 2;
  const titles = (data?.titles ?? []).filter((t) => kind === 'all' || t.type === kind);
  const channels = kind === 'all' || kind === 'channel' ? (data?.channels ?? []) : [];
  const empty = !idle && data && titles.length === 0 && channels.length === 0;

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <main className="flex flex-col gap-5 pt-6">
        <div className="px-4 md:px-12">
          <form
            role="search"
            onSubmit={(event) => {
              event.preventDefault();
              remember();
            }}
            className="glass flex h-14 items-center gap-3 rounded-full pr-2.5 pl-5 focus-within:border-brass!"
          >
            <SearchIcon className="size-5 shrink-0 text-ash" />
            <input
              autoFocus
              aria-label="Search"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Films, series, channels, people"
              className="min-w-0 flex-1 bg-transparent text-xl tracking-[-0.02em] text-bone outline-none focus-visible:outline-none placeholder:text-ash"
            />
            {isFetching && <span className="shrink-0 text-xs text-ash">Searching…</span>}
            {input && <Chip onClick={() => setInput('')}>Clear</Chip>}
          </form>
        </div>

        {idle ? (
          <Discover
            recent={recent}
            onPick={setInput}
            onForget={() => {
              writeRecent([]);
              setRecent([]);
            }}
          />
        ) : (
          /* Following any result counts as having used the search. */
          <div
            className="flex flex-col gap-5"
            onClickCapture={(event) => (event.target as HTMLElement).closest('a') && remember()}
          >
            <div className="no-scrollbar flex gap-1.5 overflow-x-auto px-4 py-1 md:px-12">
              {KINDS.map((option) => (
                <Chip key={option.value} on={kind === option.value} onClick={() => setKind(option.value)}>
                  {option.label}
                </Chip>
              ))}
            </div>

            {empty && !isFetching && (
              <p className="px-4 text-sm text-ash md:px-12">
                No results for <span className="text-bone">{debounced}</span>.
              </p>
            )}

            {titles.length > 0 && (
              <>
                <div className="hidden md:block">
                  <FocusRail
                    key={`${titles[0].id}-${kind}`}
                    rail={{ title: 'Top result', titles: titles.slice(0, RAIL_RESULTS) }}
                  />
                </div>
                {/* A phone: the best match large, the rest as rows. */}
                <section className="flex flex-col gap-2 px-4 md:hidden">
                  <SectionHead title="Top result" />
                  <Link
                    href={`/title/${titles[0].slug}`}
                    className="focus-brass relative mb-1 flex aspect-video items-end overflow-hidden rounded-2xl bg-night-3 p-3 no-underline"
                  >
                    {(titles[0].backdropUrl ?? titles[0].posterUrl) && (
                      <Image src={(titles[0].backdropUrl ?? titles[0].posterUrl)!} alt="" fill sizes="100vw" className="object-cover" />
                    )}
                    <span className="absolute inset-0 bg-linear-to-t from-night/90 to-transparent" />
                    <strong className="relative text-lg font-medium">{titles[0].name}</strong>
                  </Link>
                  {titles.slice(1).map((title) => (
                    <MediaRow
                      key={title.id}
                      href={`/title/${title.slug}`}
                      image={title.backdropUrl ?? title.posterUrl}
                      title={title.name}
                      detail={[title.year, title.type === 'SERIES' ? 'Series' : 'Movie'].filter(Boolean).join(' · ')}
                    />
                  ))}
                </section>
              </>
            )}

            {channels.length > 0 && (
              <section className="flex flex-col gap-3 px-4 md:px-12">
                <SectionHead title="Channels" meta={`${channels.length}`} />
                <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                  {channels.map((channel) => (
                    <Link
                      key={channel.id}
                      href={`/watch/channel/${channel.id}`}
                      className="focus-brass flex items-center gap-3 rounded-[10px] bg-night-3 p-2.5 no-underline transition hover:bg-bone/10"
                    >
                      <span className="relative size-11 shrink-0 overflow-hidden rounded-lg bg-night-2">
                        {channel.logoUrl && (
                          <Image src={channel.logoUrl} alt="" fill sizes="44px" className="object-cover" />
                        )}
                      </span>
                      <span className="min-w-0">
                        <strong className="block truncate text-sm font-medium">{channel.name}</strong>
                        <span className="block truncate text-xs text-ash">{channel.now?.title ?? channel.category}</span>
                      </span>
                      <span className="mr-1 ml-auto flex shrink-0 items-center gap-1.5 text-xs text-brass-hot">
                        <LiveDot />
                        {channel.now ? <LocalTime iso={channel.now.endsAt} /> : 'Live'}
                      </span>
                    </Link>
                  ))}
                </div>
              </section>
            )}

            {titles.length > RAIL_RESULTS && (
              <section className="hidden flex-col gap-3 px-4 md:flex md:px-12">
                <SectionHead title="Titles" meta={`${titles.length}`} />
                <div className={GRID}>
                  {titles.slice(RAIL_RESULTS).map((title) => (
                    <PosterCard
                      key={title.id}
                      title={title}
                      className="w-full"
                      tags={title.rating ? [formatRating(title.rating)] : undefined}
                    />
                  ))}
                </div>
              </section>
            )}
          </div>
        )}
      </main>

      <TabBar />
    </div>
  );
}

/** What the page offers before anything is typed. */
function Discover({
  recent,
  onPick,
  onForget,
}: {
  recent: string[];
  onPick: (query: string) => void;
  onForget: () => void;
}) {
  const { data: browse } = useQuery({
    queryKey: ['search-facets'],
    queryFn: () => api<BrowseResponse>('/catalog/browse?type=MOVIE'),
    staleTime: 5 * 60_000,
  });
  const { data: home } = useQuery({
    queryKey: ['home', undefined],
    queryFn: () => api<HomeResponse>('/home'),
  });
  const trending = home?.rails.find((rail) => rail.titles?.length);

  return (
    <div className="flex flex-col gap-6 px-4 md:px-12">
      {recent.length > 0 && (
        <section className="flex flex-col gap-3">
          <SectionHead title="Recent" />
          <div className="flex flex-wrap gap-1.5">
            {recent.map((query) => (
              <Chip key={query} onClick={() => onPick(query)}>
                {query}
              </Chip>
            ))}
            <Chip onClick={onForget} className="bg-transparent text-ash">
              Forget these
            </Chip>
          </div>
        </section>
      )}

      {browse && (
        <>
          <section className="flex flex-col gap-3">
            <SectionHead title="By language" />
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
              {browse.facets.language.slice(0, 6).map((bucket) => (
                <Link
                  key={bucket.value}
                  href={`/movies?language=${bucket.value}`}
                  className="focus-brass rounded-[10px] bg-night-3 p-4 no-underline transition hover:bg-bone/10"
                >
                  <strong className="block text-xl font-medium">{bucket.label}</strong>
                  <span className="text-xs text-ash">{bucket.count.toLocaleString('en')} movies</span>
                </Link>
              ))}
            </div>
          </section>

          <section className="flex flex-col gap-3">
            <SectionHead title="By genre" />
            <div className="flex flex-wrap gap-1.5">
              {browse.facets.genre.slice(0, 14).map((bucket) => (
                <Link
                  key={bucket.value}
                  href={`/browse?genre=${bucket.value}`}
                  className="focus-brass rounded-full bg-bone/10 px-3.5 py-1.5 text-[0.8125rem] no-underline transition hover:bg-bone/20"
                >
                  {bucket.label}
                </Link>
              ))}
            </div>
          </section>
        </>
      )}

      {trending?.titles && (
        <section className="flex flex-col gap-3">
          <SectionHead title={trending.title} />
          <div className={GRID}>
            {trending.titles.slice(0, 8).map((title) => (
              <PosterCard key={title.id} title={title} className="w-full" />
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
