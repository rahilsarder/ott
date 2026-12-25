'use client';

import { useQueryClient } from '@tanstack/react-query';
import type { Channel, PlaybackSession, TitleDetail } from '@ott/shared';
import { cn, formatDuration } from '@/lib/format';
import { LiveDot } from '@/projection/ui';

/** What sits under the video on an upright phone: what is playing, and what could play instead. */
export function PhoneDetails({
  session,
  channels,
  onEpisode,
  onChannel,
}: {
  session: PlaybackSession;
  channels: Channel[];
  onEpisode: (id: string) => void;
  onChannel: (id: string) => void;
}) {
  // The episode list is whatever the title page already fetched; asking the server would mean
  // minting a playback session, which counts as a play.
  const episodes = useQueryClient()
    .getQueriesData<TitleDetail>({ queryKey: ['title'] })
    .flatMap(([, title]) => title?.seasons?.flatMap((season) => season.episodes) ?? []);
  const at = episodes.findIndex((episode) => episode.id === session.id);
  const upNext = at < 0 ? [] : episodes.slice(at + 1).filter((episode) => episode.playable);

  return (
    <div className="no-scrollbar min-h-0 flex-1 overflow-y-auto px-4 pt-3 pb-[max(1.5rem,env(safe-area-inset-bottom))]">
      <h1 className="text-lg font-medium tracking-[-0.025em]">{session.title}</h1>
      {session.subtitle && <p className="text-sm text-ash">{session.subtitle}</p>}
      {session.isLive && (
        <p className="mt-1 flex items-center gap-1.5 text-xs text-brass-hot">
          <LiveDot />
          Live
        </p>
      )}

      {upNext.length > 0 && (
        <>
          <h2 className="mt-5 mb-1 text-base font-semibold">Up next</h2>
          {upNext.map((episode) => (
            <Row
              key={episode.id}
              image={episode.stillUrl}
              title={`${episode.number}. ${episode.name}`}
              detail={formatDuration(episode.durationSec)}
              onClick={() => onEpisode(episode.id)}
            />
          ))}
        </>
      )}
      {upNext.length === 0 && session.nextEpisodeId && (
        <button
          onClick={() => onEpisode(session.nextEpisodeId!)}
          className="focus-brass mt-5 min-h-11 w-full rounded-full bg-bone/10 text-sm font-semibold"
        >
          Next episode
        </button>
      )}

      {session.kind === 'channel' && channels.length > 1 && (
        <>
          <h2 className="mt-5 mb-1 text-base font-semibold">Channels</h2>
          {channels.map((channel) => (
            <Row
              key={channel.id}
              image={channel.logoUrl}
              title={channel.name}
              detail={channel.now?.title ?? channel.category}
              current={channel.id === session.id}
              onClick={() => channel.id !== session.id && onChannel(channel.id)}
            />
          ))}
        </>
      )}
    </div>
  );
}

function Row({
  image,
  title,
  detail,
  current,
  onClick,
}: {
  image: string | null;
  title: string;
  detail?: string | null;
  current?: boolean;
  onClick: () => void;
}) {
  return (
    <button
      onClick={onClick}
      aria-current={current ? 'true' : undefined}
      className={cn('focus-brass flex min-h-15 w-full items-center gap-3 rounded-xl py-1.5 text-left', current && 'bg-bone/10 px-2')}
    >
      <span className="h-13 w-22 shrink-0 overflow-hidden rounded-lg bg-night-3">
        {/* eslint-disable-next-line @next/next/no-img-element -- art from arbitrary hosts, shown small */}
        {image && <img src={image} alt="" className="size-full object-cover" />}
      </span>
      <span className="min-w-0">
        <strong className="line-clamp-2 text-sm font-medium">{title}</strong>
        {detail && <span className="block truncate text-xs text-ash">{detail}</span>}
      </span>
    </button>
  );
}
