'use client';

import Image from 'next/image';
import Link from 'next/link';
import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import type { Rail, TitleCard, TitleDetail } from '@ott/shared';
import { api } from '@/lib/api';
import { cn, formatDuration, formatRating } from '@/lib/format';
import { useSession } from '@/lib/session';
import { POSTER_SIZES, SLICE_WIDE_SIZES } from '@/lib/rail-sizes';
import { TrailerModal } from './TrailerModal';
import { Button, SectionHead } from './ui';

/** Long enough that a pointer crossing the rail does not open every slice. */
const HOVER_INTENT_MS = 140;

/**
 * A shelf of narrow slices with one open. The open slice has the room to say
 * what the title is and to start it, so choosing does not need the title page.
 */
export function FocusRail({ rail }: { rail: Pick<Rail, 'title' | 'meta' | 'href' | 'titles'> }) {
  const titles = rail.titles ?? [];
  const [open, setOpen] = useState(0);
  const [trailerId, setTrailerId] = useState<string | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const touched = useRef(false);

  if (titles.length === 0) return null;

  return (
    <section className="flex flex-col gap-3 py-4">
      <SectionHead title={rail.title} meta={rail.meta} href={rail.href} className="px-4 md:px-12" />

      <div className="no-scrollbar flex gap-2.5 overflow-x-auto px-4 py-1 md:px-12">
        {titles.map((title, index) => (
          <Slice
            key={title.id}
            title={title}
            open={index === open}
            onTrailer={setTrailerId}
            onFocus={() => setOpen(index)}
            onPointerEnter={(event) => {
              if (event.pointerType !== 'mouse') return;
              timer.current = setTimeout(() => setOpen(index), HOVER_INTENT_MS);
            }}
            onPointerLeave={() => clearTimeout(timer.current)}
            onPointerDown={(event) => {
              // Touch has no hover: the first tap opens a slice, the second follows it.
              touched.current = event.pointerType === 'touch' && index !== open;
            }}
            onLinkClick={(event) => {
              if (!touched.current) return;
              event.preventDefault();
              touched.current = false;
              setOpen(index);
            }}
          />
        ))}
      </div>

      {trailerId && <TrailerModal youtubeId={trailerId} onClose={() => setTrailerId(null)} />}
    </section>
  );
}

function Slice({
  title,
  open,
  onTrailer,
  onLinkClick,
  ...handlers
}: {
  title: TitleCard;
  open: boolean;
  onTrailer: (youtubeId: string) => void;
  onLinkClick: (event: React.MouseEvent) => void;
} & Pick<React.HTMLAttributes<HTMLDivElement>, 'onFocus' | 'onPointerEnter' | 'onPointerLeave' | 'onPointerDown'>) {
  // The list payload has no trailer id, so it is fetched for the open slice only.
  // Shares its key with the title page, which then opens from cache.
  const { profile } = useSession();
  const { data: detail } = useQuery({
    queryKey: ['title', title.slug, profile?.id],
    queryFn: () => api<TitleDetail>(`/catalog/titles/${title.slug}`),
    enabled: open,
    staleTime: 5 * 60_000,
  });

  const poster = title.posterUrl ?? title.backdropUrl;
  const backdrop = title.backdropUrl ?? title.posterUrl;
  const facts = [
    title.type === 'SERIES' ? 'Series' : 'Movie',
    title.year,
    title.type === 'SERIES' ? '' : formatDuration(title.durationSec),
    formatRating(title.rating),
  ].filter(Boolean);
  const playHref = title.type === 'SERIES' ? `/title/${title.slug}` : `/watch/movie/${title.id}`;

  return (
    <div
      {...handlers}
      className={cn(
        'slice chamfer-md relative shrink-0 overflow-hidden bg-night-3',
        open && 'is-open',
      )}
    >
      {poster && (
        <Image src={poster} alt="" fill sizes={POSTER_SIZES} className="slice-tall object-cover" />
      )}
      {backdrop && (
        <Image src={backdrop} alt="" fill sizes={SLICE_WIDE_SIZES} className="slice-wide object-cover" />
      )}
      {!open && !poster && (
        <span aria-hidden className="absolute inset-x-2 top-3 text-xs break-words text-ash">
          {title.name}
        </span>
      )}
      <span aria-hidden className="absolute inset-0 bg-linear-to-t from-night/95 via-night/30 to-transparent" />

      {/* The whole slice leads to the title; the buttons sit above this link. */}
      <Link
        href={`/title/${title.slug}`}
        onClick={onLinkClick}
        aria-label={title.name}
        className="focus-brass absolute inset-0 z-1 rounded-[10px] focus-visible:-outline-offset-4"
      />

      {open && (
        <span aria-hidden className="chamfer-md pointer-events-none absolute inset-0 z-3 border-[1.5px] border-brass" />
      )}

      <div className="slice-more pointer-events-none absolute inset-x-0 bottom-0 z-2 flex flex-col gap-1.5 p-4 md:p-5">
        <span className="text-xs text-brass-hot">{facts.join(' · ')}</span>
        <strong className="line-clamp-2 text-2xl leading-tight font-medium tracking-[-0.025em] md:text-[2rem]">
          {title.name}
        </strong>
        {title.synopsis && <p className="line-clamp-2 max-w-[52ch] text-[0.8125rem] text-[#b8afa3]">{title.synopsis}</p>}
        <div className="pointer-events-auto flex gap-2 pt-1.5">
          <Link href={playHref} className="contents">
            <Button>{title.type === 'SERIES' ? 'Episodes' : 'Play'}</Button>
          </Link>
          {detail?.trailerYoutubeId && (
            <Button variant="quiet" onClick={() => onTrailer(detail.trailerYoutubeId!)}>
              Trailer
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
