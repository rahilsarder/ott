import type { PrismaService } from '../common/prisma.service';

type EpisodeDb = Pick<PrismaService, 'episode'>;

/**
 * Next episode within the season, else the first episode of the next season.
 * Drives the player's autoplay countdown and its "next episode" button.
 */
export async function findNextEpisodeId(
  prisma: EpisodeDb,
  titleId: string,
  seasonNumber: number,
  episodeNumber: number,
): Promise<string | null> {
  const withinSeason = await prisma.episode.findFirst({
    where: { titleId, season: { number: seasonNumber }, number: { gt: episodeNumber } },
    orderBy: { number: 'asc' },
    select: { id: true },
  });
  if (withinSeason) return withinSeason.id;

  const nextSeason = await prisma.episode.findFirst({
    where: { titleId, season: { number: { gt: seasonNumber } } },
    orderBy: [{ season: { number: 'asc' } }, { number: 'asc' }],
    select: { id: true },
  });
  return nextSeason?.id ?? null;
}

/** Previous episode within the season, else the last episode of the previous season. */
export async function findPreviousEpisodeId(
  prisma: EpisodeDb,
  titleId: string,
  seasonNumber: number,
  episodeNumber: number,
): Promise<string | null> {
  const withinSeason = await prisma.episode.findFirst({
    where: { titleId, season: { number: seasonNumber }, number: { lt: episodeNumber } },
    orderBy: { number: 'desc' },
    select: { id: true },
  });
  if (withinSeason) return withinSeason.id;

  const previousSeason = await prisma.episode.findFirst({
    where: { titleId, season: { number: { lt: seasonNumber } } },
    orderBy: [{ season: { number: 'desc' } }, { number: 'desc' }],
    select: { id: true },
  });
  return previousSeason?.id ?? null;
}
