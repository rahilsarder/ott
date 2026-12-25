'use client';

import Image from 'next/image';
import Link from 'next/link';
import type { TitleCard } from '@ott/shared';
import { formatDuration, formatRating } from '@/lib/format';
import { Button } from './ui';

/**
 * The Home hero: full-bleed artwork that runs under the floating navigation and
 * dissolves into the page. Its height leaves the first shelf showing.
 */
const FRAME = 'relative -mt-16 flex h-[clamp(420px,57svh,1100px)] items-end overflow-hidden';

export function FeatureFrame({
  title,
  eyebrow,
  playHref,
  playLabel,
  onSave,
  saved,
}: {
  title: TitleCard;
  /** "Continue watching · 42 min left" */
  eyebrow?: string;
  playHref: string;
  playLabel: string;
  onSave?: () => void;
  saved?: boolean;
}) {
  const facts = [
    title.type === 'SERIES' ? 'Series' : 'Movie',
    title.year ? String(title.year) : '',
    title.type === 'SERIES' ? '' : formatDuration(title.durationSec),
    formatRating(title.rating),
    title.genres
      .slice(0, 2)
      .map((g) => g.name)
      .join(', '),
  ].filter(Boolean);

  return (
    <section className={FRAME}>
      {/* A phone frame is portrait, so it takes the poster; swapped in CSS. */}
      {(title.posterUrl ?? title.backdropUrl) && (
        <Image
          src={(title.posterUrl ?? title.backdropUrl)!}
          alt=""
          fill
          priority
          sizes="100vw"
          className="object-cover sm:hidden"
        />
      )}
      {title.backdropUrl && (
        <Image
          src={title.backdropUrl}
          alt=""
          fill
          priority
          sizes="100vw"
          className="hidden object-cover object-[50%_25%] sm:block"
        />
      )}
      <span aria-hidden className="absolute inset-0 bg-linear-to-t from-night via-night/55 via-30% to-transparent" />
      <span aria-hidden className="absolute inset-0 hidden bg-linear-to-r from-night/85 via-night/30 to-transparent sm:block" />
      {/* Keeps the pill legible over a bright sky. */}
      <span aria-hidden className="absolute inset-x-0 top-0 h-28 bg-linear-to-b from-night/70 to-transparent" />

      <div className="relative z-1 flex max-w-2xl flex-col items-start gap-3 px-4 pb-6 md:px-12 md:pb-8">
        {eyebrow && <span className="text-xs text-brass-hot">{eyebrow}</span>}
        <h1 className="text-[clamp(2.25rem,5.6vw,6rem)] leading-[1.02] font-medium tracking-[-0.025em] text-balance">
          {title.name}
        </h1>
        <p className="text-sm text-[#b8afa3]">{facts.join(' · ')}</p>
        <div className="flex flex-wrap items-center gap-2 pt-2">
          <Link href={playHref} className="contents">
            <Button>{playLabel}</Button>
          </Link>
          <Link href={`/title/${title.slug}`} className="contents">
            <Button variant="quiet">Details</Button>
          </Link>
          {onSave && (
            <Button variant="quiet" onClick={onSave} aria-pressed={saved}>
              {saved ? '✓ In my list' : '＋ My list'}
            </Button>
          )}
        </div>
      </div>
    </section>
  );
}

/** Matching skeleton, so the first paint reserves the same space. */
export function FeatureFrameSkeleton() {
  return (
    <section className={FRAME}>
      <div className="flex w-full max-w-2xl flex-col gap-3 px-4 pb-8 md:px-12">
        <div className="h-14 w-2/3 animate-pulse rounded-full bg-night-2" />
        <div className="h-4 w-1/3 animate-pulse rounded-full bg-night-2" />
      </div>
    </section>
  );
}
