'use client';

import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import type { TitleDetail } from '@ott/shared';
import { PlayIcon } from '@/components/icons';
import { cn } from '@/lib/format';

const COUNTDOWN_SEC = 10;

interface Props {
  onPlay: () => void;
  onDismiss: () => void;
  /**
   * Starts a countdown that auto-advances to the next episode. Only
   * appropriate once the video has genuinely finished — the early offer
   * (still inside the credits-lead window, before the real `ended` event)
   * is a guess at timing, not a fact, so it must never force playback
   * forward on its own; it just sits there until the viewer acts or the
   * episode actually ends.
   */
  autoAdvance: boolean;
  episodeId: string;
  /** Used when the episode's own still is not to hand. */
  fallbackImage: string | null;
  /** Under the video on an upright phone, floating over it everywhere else. */
  inline?: boolean;
}

export function NextEpisodeCard({ onPlay, onDismiss, autoAdvance, episodeId, fallbackImage, inline }: Props) {
  const [remaining, setRemaining] = useState(COUNTDOWN_SEC);
  // The playback session says nothing about the next episode. Someone who came
  // through the title page already has it cached; asking the server would mean
  // minting a playback session, which counts as a play.
  const episode = useQueryClient()
    .getQueriesData<TitleDetail>({ queryKey: ['title'] })
    .flatMap(([, title]) => title?.seasons?.flatMap((season) => season.episodes) ?? [])
    .find((item) => item.id === episodeId);
  const still = episode?.stillUrl ?? fallbackImage;

  useEffect(() => {
    if (!autoAdvance) return;
    const timer = setInterval(() => setRemaining((v) => v - 1), 1000);
    return () => clearInterval(timer);
  }, [autoAdvance]);

  useEffect(() => {
    if (autoAdvance && remaining <= 0) onPlay();
  }, [autoAdvance, remaining, onPlay]);

  const progress = autoAdvance ? ((COUNTDOWN_SEC - remaining) / COUNTDOWN_SEC) * 100 : 0;

  return (
    <div
      className={cn(
        'glass animate-rise z-30 flex flex-col gap-2 rounded-2xl p-3',
        inline ? 'mx-4 mt-3 shrink-0' : 'absolute right-3 bottom-40 w-72 max-h-[calc(100%-1rem)] overflow-hidden md:right-6 md:w-80',
      )}
    >
      {still && (
        // eslint-disable-next-line @next/next/no-img-element -- a small still, already sized by its source
        <img src={still} alt="" className="aspect-video w-full rounded-[10px] object-cover max-sm:hidden [@media(max-height:500px)]:hidden" />
      )}
      <p className="text-xs text-brass-hot">
        {autoAdvance ? `Next episode in ${Math.max(0, remaining)}s` : 'Up next'}
      </p>
      {episode && <strong className="truncate text-base font-medium">{episode.name}</strong>}
      {autoAdvance && (
        <div className="h-[3px] overflow-hidden rounded-full bg-bone/20">
          <div className="h-full bg-brass transition-[width] duration-1000 ease-linear" style={{ width: `${progress}%` }} />
        </div>
      )}
      <div className="flex gap-2 pt-1">
        <button
          onClick={onPlay}
          className="focus-brass flex flex-1 items-center justify-center gap-2 rounded-full bg-bone py-2 font-semibold text-night transition hover:bg-white"
        >
          <PlayIcon className="h-5 w-5" />
          Play now
        </button>
        <button
          onClick={onDismiss}
          className="focus-brass rounded-full bg-bone/10 px-4 py-2 font-semibold text-bone transition hover:bg-bone/20"
        >
          {autoAdvance ? 'Cancel' : 'Dismiss'}
        </button>
      </div>
    </div>
  );
}
