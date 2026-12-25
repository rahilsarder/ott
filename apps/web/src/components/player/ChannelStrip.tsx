'use client';

import type { Channel } from '@ott/shared';
import { cn } from '@/lib/format';

/** Change channel without leaving the player. */
export function ChannelStrip({
  channels,
  currentId,
  onPick,
}: {
  channels: Channel[];
  currentId: string;
  onPick: (id: string) => void;
}) {
  return (
    <div className="no-scrollbar flex gap-2.5 overflow-x-auto p-1">
      {channels.map((channel) => {
        const current = channel.id === currentId;
        return (
          <button
            key={channel.id}
            onClick={() => !current && onPick(channel.id)}
            aria-current={current ? 'true' : undefined}
            className={cn(
              'focus-brass glass w-36 shrink-0 rounded-[10px] p-1.5 pb-2 text-left transition hover:border-brass md:w-48',
              current && 'border-brass',
            )}
          >
            <span className="block aspect-video overflow-hidden rounded-md bg-night-2 max-md:hidden">
              {channel.logoUrl && (
                // eslint-disable-next-line @next/next/no-img-element -- channel art from arbitrary hosts, shown small
                <img src={channel.logoUrl} alt="" className="size-full object-cover" />
              )}
            </span>
            <strong className="mt-1.5 block truncate px-1 text-[0.8125rem] font-medium">{channel.name}</strong>
            <span className="block truncate px-1 text-[0.6875rem] text-ash">{channel.now?.title ?? channel.category}</span>
          </button>
        );
      })}
    </div>
  );
}
