'use client';

import type { Rail } from '@ott/shared';
import { resumeLabel } from '@/lib/resume-label';
import { LiveCard, RailCard } from './cards';
import { SectionHead } from './ui';

/**
 * Fades the trailing edge so a row reads as continuing past the window.
 *
 * A scrolling row also scrolls vertically if its content overflows, and a
 * focused card grows by 4.5%. The padding holds that growth and the focus ring
 * (it follows the poster width); the negative margin keeps the spacing as it was.
 */
const ROW =
  'no-scrollbar flex gap-3 overflow-x-auto px-4 pr-[10%] md:px-12 md:pr-[10%] ' +
  'py-[calc(var(--poster-w)*0.035+6px)] -my-[calc(var(--poster-w)*0.035+2px)] ' +
  '[mask-image:linear-gradient(90deg,#000_90%,transparent)]';

/** One shelf of posters, or of channels for a live rail. */
export function RailRow({ rail }: { rail: Rail }) {
  const items = buildItems(rail);
  if (items.length === 0) return null;

  return (
    <section className="flex flex-col gap-3 py-4">
      <SectionHead title={rail.title} meta={rail.meta} href={rail.href} className="px-4 md:px-12" />
      <div className={ROW}>{items}</div>
    </section>
  );
}

function buildItems(rail: Rail): React.ReactNode[] {
  if (rail.kind === 'live' && rail.channels?.length) {
    return rail.channels.map((channel) => (
      <LiveCard
        key={channel.id}
        name={channel.name}
        logoUrl={channel.logoUrl}
        now={channel.now}
        href={`/watch/channel/${channel.id}`}
      />
    ));
  }

  if (rail.kind === 'continue' && rail.continueItems?.length) {
    return rail.continueItems.map((item) => (
      <RailCard
        key={`${item.kind}-${item.id}`}
        title={item.title}
        href={`/watch/${item.kind}/${item.id}`}
        tick={resumeLabel(item)}
        percent={item.percent}
      />
    ));
  }

  return (rail.titles ?? []).map((title) => <RailCard key={title.id} title={title} />);
}

export function RailRowSkeleton() {
  return (
    <section className="flex flex-col gap-3 py-4">
      <div className="mx-4 h-6 w-44 animate-pulse rounded-full bg-night-2 md:mx-12" />
      <div className="flex gap-3 overflow-hidden px-4 py-1 md:px-12">
        {[0, 1, 2, 3, 4, 5, 6, 7].map((i) => (
          <div
            key={i}
            className="chamfer-md aspect-[2/3] w-[var(--poster-w)] shrink-0 animate-pulse bg-night-2"
            style={{ animationDelay: `${i * 70}ms` }}
          />
        ))}
      </div>
    </section>
  );
}
