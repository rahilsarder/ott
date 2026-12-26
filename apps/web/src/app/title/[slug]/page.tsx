'use client';

import Image from 'next/image';
import Link from 'next/link';
import { use, useEffect, useMemo, useRef, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import type { Paginated, TitleCard as TitleCardModel, TitleDetail } from '@ott/shared';
import { api } from '@/lib/api';
import { getLocalProgress } from '@/lib/local-progress';
import { useSession } from '@/lib/session';
import { useWatchlist } from '@/lib/use-watchlist';
import { loadYoutubeIframeApi, type YoutubePlayer } from '@/lib/youtube-iframe-api';
import { cn, formatDuration, formatRating } from '@/lib/format';
import { MuteIcon, VolumeIcon } from '@/components/icons';
import { PersonCard, PosterCard } from '@/projection/cards';
import { EpisodeRow, SeasonPicker } from '@/projection/episodes';
import { TabBar, TopNav } from '@/projection/shell';
import { TrailerModal } from '@/projection/TrailerModal';
import { Button, SectionHead } from '@/projection/ui';

/** Dwell before the hero trailer autoplays — long enough that a viewer just
 *  passing through isn't immediately hit with video+audio, short enough that
 *  someone reading the synopsis still sees it kick in. */
const HERO_TRAILER_DWELL_MS = 3000;

export default function TitlePage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = use(params);
  return <TitleView slug={slug} />;
}

function TitleView({ slug }: { slug: string }) {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { profile, user } = useSession();
  const [seasonIndex, setSeasonIndex] = useState(0);

  const { data: title, isLoading } = useQuery({
    queryKey: ['title', slug, profile?.id],
    queryFn: () => api<TitleDetail>(`/catalog/titles/${slug}`),
  });

  // Server-side episode.progressSec (already in the response above) only
  // exists for a signed-in profile — an anonymous viewer's progress lives in
  // this device's localStorage instead (see EpisodeRow, which prefers the
  // server value and falls back to this). Read after mount, not during
  // render: localStorage doesn't exist during SSR, and reading it
  // synchronously here would produce a server/client hydration mismatch.
  const [localEpisodeProgress, setLocalEpisodeProgress] = useState<Map<string, number>>(new Map());
  useEffect(() => {
    if (!title) return;
    const map = new Map<string, number>();
    for (const season of title.seasons) {
      for (const episode of season.episodes) {
        const local = getLocalProgress('episode', episode.id);
        if (local) map.set(episode.id, local.positionSec);
      }
    }
    setLocalEpisodeProgress(map);
  }, [title]);

  const playHref = title?.resume
    ? `/watch/${title.resume.kind}/${title.resume.id}`
    : title?.type === 'MOVIE'
      ? `/watch/movie/${title.id}`
      : null;

  // `?play=1` from a card's play button starts without a second click.
  useEffect(() => {
    if (title && playHref && searchParams.get('play') === '1') router.replace(playHref);
  }, [title, playHref, searchParams, router]);

  if (isLoading || !title) {
    return (
      <div className="min-h-dvh bg-night font-projection text-bone">
        <TopNav />
        <div className="-mt-16 h-[clamp(520px,78svh,1200px)] animate-pulse bg-night-2" />
      </div>
    );
  }

  const season = title.seasons[seasonIndex];

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      <Hero title={title} playHref={playHref} />

      <div className="grid gap-10 px-4 pt-8 md:grid-cols-[minmax(0,1fr)_240px] md:px-12">
        <div className="flex min-w-0 flex-col gap-10">
          {title.type === 'SERIES' && title.seasons.length > 0 && (
            <section className="flex flex-col gap-4">
              <SectionHead
                title="Episodes"
                meta={season ? `${season.name || `Season ${season.number}`} · ${season.episodes.length} episodes` : undefined}
              />
              <SeasonPicker seasons={title.seasons} activeIndex={seasonIndex} onSelect={setSeasonIndex} />

              <div className="-mx-4 flex flex-col md:mx-0">
                {season?.episodes.map((episode) => (
                  <EpisodeRow
                    key={episode.id}
                    episode={episode}
                    href={`/watch/episode/${episode.id}`}
                    localProgressSec={localEpisodeProgress.get(episode.id)}
                  />
                ))}
              </div>
            </section>
          )}

          {title.cast.length > 0 && (
            <section className="flex flex-col gap-4">
              <SectionHead title="Cast" meta={`${title.cast.length} credited`} />
              <div className="no-scrollbar flex gap-4 overflow-x-auto pb-1">
                {title.cast.map((person) => (
                  <PersonCard key={`${person.personId}-${person.role}`} person={person} />
                ))}
              </div>
            </section>
          )}

          {title.crew.length > 0 && (
            <section className="flex flex-col gap-4">
              <SectionHead title="Crew" />
              <div className="no-scrollbar flex gap-4 overflow-x-auto pb-1">
                {title.crew.map((person) => (
                  <PersonCard key={`${person.personId}-${person.role}`} person={person} />
                ))}
              </div>
            </section>
          )}

          <MoreLikeThis title={title} />
        </div>

        <Facts title={title} />
      </div>

      {playHref && <StickyResume title={title} playHref={playHref} />}
      <TabBar />
    </div>
  );
}

/* ── Hero ────────────────────────────────────────────────────────────────── */

function Hero({ title, playHref }: { title: TitleDetail; playHref: string | null }) {
  const { inList, toggle, pending } = useWatchlist(title.id);
  const frameRef = useRef<HTMLElement>(null);
  const playerHostRef = useRef<HTMLDivElement>(null);
  const playerRef = useRef<YoutubePlayer | null>(null);
  const [dwellPassed, setDwellPassed] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [inView, setInView] = useState(false);
  const [trailerPlaying, setTrailerPlaying] = useState(false);
  // Starts muted on every (re)mount — required for autoplay to reliably work at
  // all across browsers — with a visible toggle so a viewer can opt into sound
  // with one real click, which also satisfies the browser's user-gesture
  // requirement for audio.
  const [trailerMuted, setTrailerMuted] = useState(true);

  useEffect(() => {
    if (!title.trailerYoutubeId) return;
    const timer = setTimeout(() => setDwellPassed(true), HERO_TRAILER_DWELL_MS);
    return () => clearTimeout(timer);
  }, [title.trailerYoutubeId]);

  useEffect(() => {
    if (!title.trailerYoutubeId) return;
    const node = frameRef.current;
    if (!node) return;
    const observer = new IntersectionObserver(([entry]) => setInView(entry.isIntersecting), { threshold: 0.4 });
    observer.observe(node);
    return () => observer.disconnect();
  }, [title.trailerYoutubeId]);

  // Re-entering view after the dwell has already passed resumes immediately —
  // the delay is a first-load courtesy, not something to repeat every scroll.
  const showTrailer = Boolean(title.trailerYoutubeId) && dwellPassed && inView && !modalOpen;
  const trailerYoutubeId = title.trailerYoutubeId;

  // Plain iframe embeds have no way to react to the video ending, so a loop
  // has to go through YouTube's own loop=1&playlist=<id> param — which
  // triggers "playlist mode" and brings back a prev/pause/next control
  // cluster that controls=0 does not suppress. Driving the player through
  // the real IFrame API instead means we see the ended state ourselves and
  // restart it manually, so nothing YouTube-owned ever needs to render.
  //
  // The API replaces whatever element it's given with its own iframe,
  // entirely outside React's reconciliation. React must never be handed
  // that element to render/unmount itself, or it eventually tries to
  // remove a node the API already swapped out from under it and crashes
  // ("removeChild... not a child of this node"). playerHostRef points at
  // a permanent wrapper div (always rendered, see below); the actual
  // mount target is created here imperatively instead, so React never
  // tracks the node the API touches.
  useEffect(() => {
    if (!showTrailer || !trailerYoutubeId || !playerHostRef.current) return;
    let cancelled = false;
    let player: YoutubePlayer | null = null;
    let revealTimer: ReturnType<typeof setTimeout> | undefined;
    const host = playerHostRef.current;
    const mountPoint = document.createElement('div');
    host.appendChild(mountPoint);

    void loadYoutubeIframeApi().then((YT) => {
      if (cancelled) return;
      player = new YT.Player(mountPoint, {
        // Matches TrailerModal's youtube-nocookie.com choice — this plays
        // automatically with no click from the viewer, so it should be at
        // least as conservative about tracking cookies as the click-to-open
        // version was.
        host: 'https://www.youtube-nocookie.com',
        videoId: trailerYoutubeId,
        playerVars: {
          autoplay: 1,
          mute: 1,
          controls: 0,
          rel: 0,
          modestbranding: 1,
          disablekb: 1,
          iv_load_policy: 3,
          playsinline: 1,
        },
        events: {
          onReady: (event) => {
            playerRef.current = event.target;
            // The API replaces our container with its own iframe rather than
            // filling it, so the crop/no-interaction treatment has to be
            // applied to that generated element directly. The width and height
            // are object-fit: cover for a 16:9 video, in container units.
            event.target.getIframe().className =
              'pointer-events-none absolute top-1/2 left-1/2 h-[max(56.25cqw,100cqh)] w-[max(100cqw,177.78cqh)] max-w-none -translate-x-1/2 -translate-y-1/2';
          },
          onStateChange: (event) => {
            if (event.data === YT.PlayerState.PLAYING) {
              // Cross-origin iframe — nothing inside it (including its own
              // brief play/pause icon flash on this exact transition) is
              // reachable from our CSS/JS at all. Rather than fight that,
              // the poster stays covering the video until we know we're
              // past this state, so the flash plays out unseen behind it.
              // The extra 400ms is a buffer for the flash itself, which can
              // still be animating in the same instant this event fires.
              revealTimer = setTimeout(() => setTrailerPlaying(true), 400);
            }
            if (event.data === YT.PlayerState.ENDED) {
              event.target.seekTo(0, true);
              event.target.playVideo();
            }
          },
        },
      });
    });

    return () => {
      cancelled = true;
      clearTimeout(revealTimer);
      player?.destroy();
      playerRef.current = null;
      // Belt and suspenders: destroy() should already remove whatever the
      // API put here, but the host div (React-owned) must come back empty
      // regardless, ready for the next imperative mount.
      host.replaceChildren();
      // Reset so the next mount (e.g. scrolling back into view) waits for
      // its own PLAYING signal rather than instantly revealing a stale one,
      // and so the mute button reflects the fresh player's real muted-by-default state.
      setTrailerPlaying(false);
      setTrailerMuted(true);
    };
  }, [showTrailer, trailerYoutubeId]);

  const toggleTrailerMute = () => {
    const player = playerRef.current;
    if (!player) return;
    if (trailerMuted) player.unMute();
    else player.mute();
    setTrailerMuted((m) => !m);
  };

  const [fullSynopsis, setFullSynopsis] = useState(false);

  const facts = [
    formatRating(title.rating),
    title.type === 'SERIES'
      ? `${title.seasons.length} season${title.seasons.length === 1 ? '' : 's'}`
      : formatDuration(title.durationSec),
    ...title.genres.map((g) => g.name),
  ].filter(Boolean);

  return (
    /*
     * Full-bleed, under the floating navigation. A size container, so the
     * trailer can be cropped to cover it whatever its shape.
     */
    <section
      ref={frameRef}
      className="relative -mt-16 flex h-[clamp(520px,78svh,1200px)] items-end overflow-hidden bg-night-3 [container-type:size]"
    >
        {trailerYoutubeId && (
          // Always rendered whenever there's a trailer at all — never
          // conditioned on showTrailer. The effect above is what actually
          // creates/destroys the player (so scrolling away genuinely stops
          // playback and audio); this div only needs to exist as a stable
          // home for it to imperatively mount into and clear back out of.
          // Out of the flow: until onReady the API's iframe is an ordinary
          // 640px box, which would otherwise push the title across the row.
          <div ref={playerHostRef} className="pointer-events-none absolute inset-0" />
        )}
        {(title.posterUrl ?? title.backdropUrl) && (
          <Image
            src={(title.posterUrl ?? title.backdropUrl)!}
            alt=""
            fill
            priority
            sizes="100vw"
            className={cn(
              'object-cover sm:hidden',
              trailerPlaying && 'opacity-0 transition-opacity duration-700',
            )}
          />
        )}
        {title.backdropUrl && (
          <Image
            src={title.backdropUrl}
            alt=""
            fill
            priority
            sizes="100vw"
            className={cn(
              'hidden object-cover object-[50%_25%] sm:block',
              trailerPlaying && 'opacity-0 transition-opacity duration-700',
            )}
          />
        )}
        <span aria-hidden className="absolute inset-0 bg-linear-to-t from-night via-night/55 via-30% to-transparent" />
        <span aria-hidden className="absolute inset-0 hidden bg-linear-to-r from-night/90 via-night/45 to-night/20 sm:block" />
        <span aria-hidden className="absolute inset-x-0 top-0 h-28 bg-linear-to-b from-night/70 to-transparent" />
        {trailerPlaying && (
          <button
            onClick={toggleTrailerMute}
            aria-label={trailerMuted ? 'Unmute trailer' : 'Mute trailer'}
            title={trailerMuted ? 'Unmute trailer' : 'Mute trailer'}
            className="focus-brass glass absolute top-20 right-4 z-2 rounded-full p-2.5 text-bone/90 transition hover:text-brass-hot md:right-12"
          >
            {trailerMuted ? <MuteIcon className="h-5 w-5" /> : <VolumeIcon className="h-5 w-5" />}
          </button>
        )}

      <div className="relative z-1 flex w-full items-end justify-between gap-10 px-4 pb-8 md:px-12">
        <div className="flex max-w-2xl min-w-0 flex-col items-start gap-3">
          <span className="text-xs text-brass-hot">
            {[title.type === 'SERIES' ? 'Series' : 'Movie', title.year].filter(Boolean).join(' · ')}
          </span>
          <h1 className="text-[clamp(2.25rem,4.8vw,5.25rem)] leading-[1.02] font-medium tracking-[-0.025em] text-balance">
            {title.name}
          </h1>

          {/* One line on a phone; pills wrap to three there. */}
          <p className="text-xs text-bone/80 md:hidden">{facts.join(' · ')}</p>
          <ul className="hidden flex-wrap gap-2 md:flex">
            {facts.map((fact) => (
              <li key={fact} className="rounded-full bg-night-3/80 px-3 py-1 text-xs text-bone">
                {fact}
              </li>
            ))}
          </ul>

          <p className={cn('max-w-[56ch] text-sm text-[#b8afa3] md:line-clamp-3 md:text-[0.9375rem]', !fullSynopsis && 'line-clamp-3')}>
            {title.synopsis || 'No synopsis available.'}
          </p>
          {(title.synopsis?.length ?? 0) > 140 && (
            <button onClick={() => setFullSynopsis((v) => !v)} className="focus-brass -mt-1 py-1 text-xs text-brass-hot md:hidden">
              {fullSynopsis ? 'Less' : 'More'}
            </button>
          )}

          {/* On a phone: Play takes its own full-width line, the rest share the next one. */}
          <div className="flex flex-wrap items-center gap-2 pt-2 max-md:w-full max-md:[&>a>button]:min-h-11 max-md:[&>a>button]:w-full max-md:[&>button]:min-h-11 max-md:[&>button]:flex-1">
            {playHref ? (
              <Link href={playHref} className="contents max-md:block max-md:w-full">
                <Button>{title.resume?.label ?? 'Play'}</Button>
              </Link>
            ) : (
              /* No stream anywhere in this title — say so rather than offering a
                 button that leads nowhere. */
              <span className="rounded-full border border-hairline px-4 py-2.5 text-xs text-ash">Not available yet</span>
            )}
            {trailerYoutubeId && (
              <Button variant="quiet" onClick={() => setModalOpen(true)}>
                Trailer
              </Button>
            )}
            <Button variant="quiet" onClick={() => void toggle()} disabled={pending} aria-pressed={inList}>
              {inList ? '✓ In my list' : '＋ My list'}
            </Button>
          </div>
        </div>

        <MoreLikeThis title={title} compact />
      </div>

      {modalOpen && trailerYoutubeId && (
        <TrailerModal youtubeId={trailerYoutubeId} onClose={() => setModalOpen(false)} />
      )}
    </section>
  );
}

/* ── Side column ─────────────────────────────────────────────────────────── */

function Facts({ title }: { title: TitleDetail }) {
  const directors = title.crew.filter((c) => c.role === 'Director');
  const writers = title.crew.filter((c) => c.role === 'Writer' || c.role === 'Screenplay');

  const rows = [
    directors.length > 0 && { label: 'Director', value: directors.map((d) => d.name).join(', ') },
    writers.length > 0 && { label: 'Writer', value: writers.map((w) => w.name).join(', ') },
    title.genres.length > 0 && { label: 'Genres', value: title.genres.map((g) => g.name).join(', ') },
    title.rating && { label: 'Rating', value: formatRating(title.rating) },
    title.year && { label: 'Released', value: String(title.year) },
  ].filter(Boolean) as { label: string; value: string }[];

  if (rows.length === 0) return null;

  return (
    <aside className="flex flex-col gap-4 md:pt-4">
      {rows.map((row) => (
        <section key={row.label} className="flex flex-col gap-1">
          <h3 className="label-mono text-ash-dim">{row.label}</h3>
          <p className="text-sm text-ash">{row.value}</p>
        </section>
      ))}
    </aside>
  );
}

/* ── Related ─────────────────────────────────────────────────────────────── */

/** Drawn from the first genre — no dedicated endpoint needed for a simple shelf. */
function MoreLikeThis({ title, compact }: { title: TitleDetail; compact?: boolean }) {
  const genre = title.genres[0];

  const { data } = useQuery({
    queryKey: ['related', genre?.slug, title.id],
    queryFn: () => api<Paginated<TitleCardModel>>(`/catalog/titles?genre=${genre!.slug}&perPage=12`),
    enabled: Boolean(genre),
  });

  const related = useMemo(() => (data?.items ?? []).filter((t) => t.id !== title.id).slice(0, 8), [data, title.id]);
  if (related.length === 0) return null;

  if (compact) {
    return (
      <aside className="hidden w-[clamp(330px,30vw,760px)] shrink-0 flex-col gap-3 xl:flex">
        <h2 className="text-xs text-[#b8afa3]">More like this</h2>
        <div className="grid grid-cols-3 gap-3">
          {related.slice(0, 3).map((item) => (
            <PosterCard key={item.id} title={item} className="w-full" />
          ))}
        </div>
      </aside>
    );
  }

  return (
    <section className="flex flex-col gap-4 xl:hidden">
      <SectionHead title="More like this" meta={genre?.name} href={genre ? `/browse/${genre.slug}` : undefined} />
      <div className="no-scrollbar flex gap-3 overflow-x-auto pb-1">
        {related.map((item) => (
          <PosterCard key={item.id} title={item} />
        ))}
      </div>
    </section>
  );
}

/* ── Sticky resume ───────────────────────────────────────────────────────── */

/**
 * Appears on a phone once the hero has scrolled away, so a long episode list is
 * never more than a tap from continuing.
 */
function StickyResume({ title, playHref }: { title: TitleDetail; playHref: string }) {
  const [show, setShow] = useState(false);

  useEffect(() => {
    const onScroll = () => setShow(window.scrollY > 320);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  return (
    <div
      className={cn(
        'fixed inset-x-0 bottom-[4.5rem] z-40 flex items-center gap-3 border-y border-hairline bg-night/95 px-4 py-2.5 backdrop-blur transition-all md:hidden',
        show ? 'translate-y-0 opacity-100' : 'pointer-events-none translate-y-2 opacity-0',
      )}
    >
      <b className="truncate text-xs font-semibold">{title.name}</b>
      <Link href={playHref} className="contents">
        <Button className="ml-auto shrink-0 px-3 py-1.5 text-[0.6875rem]">{title.resume?.label ?? 'Play'}</Button>
      </Link>
    </div>
  );
}
