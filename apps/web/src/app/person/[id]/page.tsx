'use client';

import Image from 'next/image';
import { use } from 'react';
import { useQuery } from '@tanstack/react-query';
import type { PersonDetail } from '@ott/shared';
import { api } from '@/lib/api';
import { jobTypes } from '@/lib/job-types';
import { PosterCard } from '@/projection/cards';
import { FocusRail } from '@/projection/FocusRail';
import { MediaRow } from '@/projection/MediaRow';
import { RailRow } from '@/projection/RailRow';
import { SectionHead } from '@/projection/ui';
import { TabBar, TopNav } from '@/projection/shell';

const RAIL_TITLES = 6;

/** An acting credit is a character name, so it reads "as …"; a job title stands alone. */
function roleText(role: string) {
  return jobTypes(role.split(', ')).every((job) => job.endsWith('ctor') && job !== 'Director') ? `as ${role}` : role;
}

export default function PersonPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  return <PersonView id={id} />;
}

function PersonView({ id }: { id: string }) {
  const { data: person, isLoading, error } = useQuery({
    queryKey: ['person', id],
    queryFn: () => api<PersonDetail>(`/catalog/people/${id}`),
  });

  return (
    <div className="min-h-dvh bg-night pb-24 font-projection text-bone md:pb-16">
      <TopNav />

      {isLoading ? (
        <main className="px-4 pt-6 md:px-12">
          <div className="size-40 animate-pulse rounded-2xl bg-night-2" />
        </main>
      ) : error || !person ? (
        <main className="grid min-h-[50vh] place-items-center px-6 text-center">
          <p className="text-sm text-ash">We couldn&apos;t find that person.</p>
        </main>
      ) : (
        <main className="flex flex-col gap-6 pt-6">
          <header className="flex flex-col items-center gap-4 px-4 text-center sm:flex-row sm:items-end sm:text-left md:px-12">
            <div className="relative size-32 shrink-0 overflow-hidden rounded-full bg-night-3 sm:size-40 sm:rounded-2xl md:size-48">
              {person.profileUrl ? (
                <Image src={person.profileUrl} alt={person.name} fill sizes="192px" className="object-cover" />
              ) : (
                <span className="grid h-full place-items-center text-5xl font-medium text-ash-dim">
                  {person.name.charAt(0)}
                </span>
              )}
            </div>

            <div className="flex flex-col gap-1.5">
              <h1 className="text-3xl font-medium tracking-[-0.03em] md:text-5xl">{person.name}</h1>
              <p className="text-sm text-[#b8afa3]">
                {[
                  ...jobTypes(person.roles),
                  `${person.titles.length} title${person.titles.length === 1 ? '' : 's'} here`,
                ].join(' · ')}
              </p>
            </div>
          </header>

          {person.titles.length === 0 ? (
            /* Only catalogue titles are listed, so this is the honest empty
               state rather than a filmography nobody can play. */
            <p className="px-4 text-sm text-ash md:px-12">Nothing by {person.name} is in the catalogue yet.</p>
          ) : (
            <>
              <div className="hidden md:block">
                <FocusRail rail={{ title: 'Known for', titles: person.titles.slice(0, RAIL_TITLES) }} />
              </div>
              <div className="md:hidden">
                <RailRow rail={{ id: 'known-for', kind: 'trending', title: 'Known for', titles: person.titles.slice(0, RAIL_TITLES) }} />
              </div>
              <section className="flex flex-col gap-3 px-4 md:px-12">
                <SectionHead title="Everything here" />
                <div className="md:hidden">
                  {person.titles.map((title) => (
                    <MediaRow
                      key={title.id}
                      href={`/title/${title.slug}`}
                      image={title.backdropUrl ?? title.posterUrl}
                      title={title.name}
                      detail={[title.year, title.role && roleText(title.role)].filter(Boolean).join(' · ')}
                    />
                  ))}
                </div>
                <div className="hidden grid-cols-3 gap-3 sm:grid-cols-4 md:grid lg:grid-cols-6 xl:grid-cols-8">
                  {person.titles.map((title) => (
                    <div key={title.id} className="flex min-w-0 flex-col gap-1.5">
                      <PosterCard title={title} className="w-full" />
                      {title.role && (
                        <span className="truncate px-0.5 text-[0.6875rem] text-ash">
                          {roleText(title.role)}
                        </span>
                      )}
                    </div>
                  ))}
                </div>
              </section>
            </>
          )}
        </main>
      )}

      <TabBar />
    </div>
  );
}
