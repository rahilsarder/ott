'use client';

import { useCallback, useMemo, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { keepPreviousData, useInfiniteQuery } from '@tanstack/react-query';
import type { BrowseResponse, BrowseSort, TitleType } from '@ott/shared';
import { api } from '@/lib/api';
import { rowBuckets, type FacetKey } from '@/lib/browse';
import { PosterCard } from './cards';
import { FilterSheet, SORTS } from './FilterSheet';
import { FocusRail } from './FocusRail';
import { TabBar, TopNav } from './shell';
import { Button, Chip, SectionHead } from './ui';

/** Enough to fill a desktop row; the rest are in the sheet. */
const ROW_LANGUAGES = 7;
const RAIL_TITLES = 7;

const GRID = 'grid grid-cols-3 gap-3 sm:grid-cols-4 lg:grid-cols-6 xl:grid-cols-8';

/**
 * The faceted grid behind `/movies`, `/series`, and the type-agnostic
 * `/browse` (still reachable from a genre rail's "All →" and a title
 * page's "More like this", where mixing both types is correct — a genre spans
 * both). `lockedType` is what tells the three apart: set, it pins the query to
 * one type and hides the now-redundant Type facet; unset, `/browse` behaves as
 * it always has.
 */
export function BrowseView({
  lockedType,
  title,
  basePath,
}: {
  lockedType?: TitleType;
  /** "Movies" / "Series" and "N movies" / "N series", or "titles" for the unlocked fallback. */
  title: string;
  /** Where filters and sort get written via `router.replace`. */
  basePath: string;
}) {
  const router = useRouter();
  const params = useSearchParams();
  const [sheetOpen, setSheetOpen] = useState(false);

  const selected = useMemo<Record<FacetKey, string[]>>(
    () => ({
      type: lockedType ? [lockedType] : (params.get('type')?.split(',').filter(Boolean) ?? []),
      genre: params.get('genre')?.split(',').filter(Boolean) ?? [],
      language: params.get('language')?.split(',').filter(Boolean) ?? [],
    }),
    [params, lockedType],
  );
  const sort = (params.get('sort') as BrowseSort) ?? 'recent';

  const queryString = useMemo(() => {
    const search = new URLSearchParams();
    for (const key of ['type', 'genre', 'language'] as FacetKey[]) {
      if (selected[key].length) search.set(key, selected[key].join(','));
    }
    if (sort !== 'recent') search.set('sort', sort);
    return search.toString();
  }, [selected, sort]);

  /** Filters live in the URL, so a filtered view is shareable and survives reload. */
  const setParams = useCallback(
    (next: Record<string, string | null>) => {
      const search = new URLSearchParams(params.toString());
      for (const [key, value] of Object.entries(next)) {
        if (value) search.set(key, value);
        else search.delete(key);
      }
      router.replace(search.toString() ? `${basePath}?${search}` : basePath, { scroll: false });
    },
    [params, router, basePath],
  );

  const toggle = useCallback(
    (key: FacetKey, value: string) => {
      const current = selected[key];
      const next = current.includes(value) ? current.filter((v) => v !== value) : [...current, value];
      setParams({ [key]: next.length ? next.join(',') : null });
    },
    [selected, setParams],
  );

  const { data, isLoading, fetchNextPage, hasNextPage, isFetchingNextPage } = useInfiniteQuery({
    // basePath is folded in explicitly rather than relying on the query string
    // alone to keep pages apart — true today (an unfiltered /movies and a
    // manually-filtered /browse?type=MOVIE produce the same string) but not a
    // guarantee worth resting on if either page ever grows a default the URL
    // doesn't carry.
    queryKey: ['browse', basePath, queryString],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }) =>
      api<BrowseResponse>(`/catalog/browse?${queryString}${pageParam ? `&cursor=${pageParam}` : ''}`),
    getNextPageParam: (last) => last.nextCursor ?? undefined,
    placeholderData: keepPreviousData,
  });

  const items = data?.pages.flatMap((page) => page.items) ?? [];
  const facets = data?.pages[0]?.facets;
  const total = data?.pages[0]?.total ?? 0;
  const activeKeys = (lockedType ? (['genre', 'language'] as const) : (['type', 'genre', 'language'] as const));
  const activeCount = activeKeys.reduce((n, key) => n + selected[key].length, 0);

  const labelFor = (key: FacetKey, value: string) =>
    facets?.[key].find((b) => b.value === value)?.label ?? value;

  const clearAll = () => setParams({ ...(lockedType ? {} : { type: null }), genre: null, language: null });

  const count = (n: number) => n.toLocaleString('en');
  // The rail is a "what is new" greeting; once someone is narrowing down, it is in the way.
  const showRail = activeCount === 0 && sort === 'recent';
  const railTitles = showRail ? items.slice(0, RAIL_TITLES) : [];
  const gridTitles = items.slice(railTitles.length);
  const genres = selected.genre.length;

  // Beside the title on a wide screen; under the language row on a phone.
  const controls = (
    <>
      <Chip on={genres > 0} onClick={() => setSheetOpen(true)} disabled={!facets}>
            {genres > 0 ? `Genre · ${genres}` : 'Genre'} ▾
          </Chip>
          <select
            aria-label="Sort"
            value={sort}
            onChange={(e) => setParams({ sort: e.target.value === 'recent' ? null : e.target.value })}
            className="focus-brass cursor-pointer rounded-full bg-bone/10 px-3.5 py-1.5 text-[0.8125rem] text-bone outline-none"
          >
            {SORTS.map((option) => (
              <option key={option.value} value={option.value} className="bg-night-2">
                {option.label}
              </option>
            ))}
          </select>
    </>
  );

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <main className="flex flex-col gap-4 md:pt-4">
        <header className="flex flex-wrap items-center gap-2 px-4 md:px-12">
          <h1 className="mr-auto text-[2rem] leading-tight font-medium tracking-[-0.025em] capitalize">
            {title} <span className="text-sm tracking-normal text-ash tabular-nums">{data ? count(total) : ''}</span>
          </h1>
          <div className="hidden items-center gap-2 md:flex">{controls}</div>
        </header>

        {facets && (
          <div className="no-scrollbar flex gap-1.5 overflow-x-auto px-4 py-1 md:px-12">
            <Chip on={selected.language.length === 0} onClick={() => setParams({ language: null })}>
              All
            </Chip>
            {rowBuckets(facets.language, selected.language, ROW_LANGUAGES).map((bucket) => (
              <Chip
                key={bucket.value}
                on={selected.language.includes(bucket.value)}
                onClick={() => toggle('language', bucket.value)}
              >
                <bdi>{bucket.label}</bdi>
                <span className="ml-1.5 text-[0.6875rem] tabular-nums opacity-60">{count(bucket.count)}</span>
              </Chip>
            ))}
            <Chip onClick={() => setSheetOpen(true)}>More languages</Chip>
          </div>
        )}

        <div className="flex items-center gap-2 px-4 md:hidden">{controls}</div>

        {/* Languages already show as lit chips above; these are the rest. */}
        {activeCount > 0 && (
          <div className="flex flex-wrap gap-1.5 px-4 md:px-12">
            {activeKeys.filter((key) => key !== 'language').flatMap((key) =>
              selected[key].map((value) => (
                <Chip key={`${key}-${value}`} on onClick={() => toggle(key, value)}>
                  {labelFor(key, value)} ✕
                </Chip>
              )),
            )}
            <Chip onClick={clearAll}>Clear all</Chip>
          </div>
        )}

        {railTitles.length > 0 && (
          <FocusRail key={railTitles[0].id} rail={{ title: 'Just added', titles: railTitles }} />
        )}

        <section className="flex flex-col gap-3 px-4 md:px-12">
          {isLoading ? (
            <div className={GRID}>
              {Array.from({ length: 16 }).map((_, i) => (
                <div key={i} className="chamfer-md aspect-[2/3] animate-pulse bg-night-2" />
              ))}
            </div>
          ) : items.length === 0 ? (
            <div className="grid place-items-center rounded-2xl bg-night-2 py-24 text-center">
              <div className="flex flex-col items-center gap-3">
                <p className="text-sm text-ash">Nothing matches those filters.</p>
                {activeCount > 0 && (
                  <Button variant="quiet" onClick={clearAll}>
                    Clear filters
                  </Button>
                )}
              </div>
            </div>
          ) : (
            <>
              {showRail && gridTitles.length > 0 && <SectionHead title={`All ${title}`} />}
              <div className={GRID}>
                {gridTitles.map((item) => (
                  <PosterCard key={item.id} title={item} className="w-full" />
                ))}
              </div>

              {hasNextPage && (
                <div className="flex justify-center pt-3">
                  <Button variant="quiet" onClick={() => void fetchNextPage()} disabled={isFetchingNextPage}>
                    {isFetchingNextPage ? 'Loading…' : `Load more (${count(total - items.length)} left)`}
                  </Button>
                </div>
              )}
            </>
          )}
        </section>
      </main>

      {sheetOpen && facets && (
        <FilterSheet
          facets={facets}
          selected={selected}
          sort={sort}
          total={total}
          noun={title}
          hideType={Boolean(lockedType)}
          onToggle={toggle}
          onSort={(next) => setParams({ sort: next === 'recent' ? null : next })}
          onClear={clearAll}
          onClose={() => setSheetOpen(false)}
        />
      )}

      <TabBar />
    </div>
  );
}
