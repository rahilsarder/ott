'use client';

import { useEffect, useRef, useState } from 'react';
import type { BrowseFacets, BrowseSort, FacetBucket } from '@ott/shared';
import type { FacetKey } from '@/lib/browse';
import { useSwipeDown } from './Sheet';
import { Button, Chip, inputClass } from './ui';

export const SORTS: { value: BrowseSort; label: string }[] = [
  { value: 'recent', label: 'Recently added' },
  { value: 'title', label: 'A–Z' },
  { value: 'year', label: 'Newest first' },
];

/**
 * Every filter in one place: a panel from the right on a desktop, from the
 * bottom on a phone. A native modal dialog, which brings the focus trap, Escape
 * and returning focus to the button that opened it.
 */
export function FilterSheet({
  facets,
  selected,
  sort,
  total,
  noun,
  hideType,
  onToggle,
  onSort,
  onClear,
  onClose,
}: {
  facets: BrowseFacets;
  selected: Record<FacetKey, string[]>;
  sort: BrowseSort;
  total: number;
  noun: string;
  hideType: boolean;
  onToggle: (key: FacetKey, value: string) => void;
  onSort: (sort: BrowseSort) => void;
  onClear: () => void;
  onClose: () => void;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const [find, setFind] = useState('');

  useEffect(() => {
    const dialog = ref.current;
    dialog?.showModal();
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    // No close() here: it would fire onClose on the extra mount React does in
    // development, shutting the sheet as it opens.
    return () => {
      document.body.style.overflow = overflow;
    };
  }, []);

  // Closing through the dialog returns focus to whatever opened it.
  const close = () => ref.current?.close();

  const swipe = useSwipeDown(close);

  const needle = find.trim().toLowerCase();
  const languages = facets.language.filter(
    (b) => b.label.toLowerCase().includes(needle) || b.value.toLowerCase().includes(needle),
  );

  const group = (key: FacetKey, title: string, buckets: FacetBucket[], extra?: React.ReactNode) => (
    <section className="flex flex-col gap-2.5">
      <h3 className="text-xs text-brass">{title}</h3>
      {extra}
      <div className="flex flex-wrap gap-1.5">
        {buckets.map((bucket) => (
          <Chip key={bucket.value} on={selected[key].includes(bucket.value)} onClick={() => onToggle(key, bucket.value)}>
            <bdi>{bucket.label}</bdi>
            <span className="ml-1.5 text-[0.6875rem] tabular-nums opacity-60">{bucket.count.toLocaleString('en')}</span>
          </Chip>
        ))}
        {buckets.length === 0 && <span className="text-xs text-ash">Nothing matches.</span>}
      </div>
    </section>
  );

  return (
    <dialog
      ref={ref}
      aria-label="Filters"
      onClose={onClose}
      // A click on the dialog element itself is a click on the backdrop.
      onClick={(event) => event.target === event.currentTarget && close()}
      className="glass fixed inset-x-0 top-auto bottom-0 m-0 h-[85dvh] max-h-none w-full max-w-none rounded-t-2xl p-0 text-bone backdrop:bg-night/60 md:inset-y-3 md:right-3 md:left-auto md:h-auto md:w-[440px] md:rounded-2xl"
    >
      <div className="flex h-full flex-col gap-4 p-5">
        <div {...swipe} className="flex touch-none items-center justify-between">
          <h2 className="text-base font-medium">Filters</h2>
          <Button variant="quiet" className="px-3 py-1.5" onClick={close}>
            Close
          </Button>
        </div>

        <div className="no-scrollbar flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto p-1">
          {group(
            'language',
            'Language',
            languages,
            <input
              value={find}
              onChange={(e) => setFind(e.target.value)}
              placeholder="Find a language"
              aria-label="Find a language"
              className={inputClass}
            />,
          )}
          {!hideType && facets.type.length > 0 && group('type', 'Type', facets.type)}
          {group('genre', 'Genre', facets.genre)}
          <section className="flex flex-col gap-2.5">
            <h3 className="text-xs text-brass">Sort</h3>
            <div className="flex flex-wrap gap-1.5">
              {SORTS.map((option) => (
                <Chip key={option.value} on={sort === option.value} onClick={() => onSort(option.value)}>
                  {option.label}
                </Chip>
              ))}
            </div>
          </section>
        </div>

        <div className="flex gap-2">
          <Button className="flex-1" onClick={close}>
            Show {total.toLocaleString('en')} {noun}
          </Button>
          <Button variant="quiet" onClick={onClear}>
            Clear
          </Button>
        </div>
      </div>
    </dialog>
  );
}
