import { describe, expect, it, vi } from 'vitest';
import { findNextEpisodeId, findPreviousEpisodeId } from '../src/playback/episode-neighbours';

function fake() {
  const findFirst = vi.fn();
  return { prisma: { episode: { findFirst } } as never, findFirst };
}

describe('findPreviousEpisodeId', () => {
  it('returns the previous episode in the same season', async () => {
    const { prisma, findFirst } = fake();
    findFirst.mockResolvedValueOnce({ id: 'e2' });
    expect(await findPreviousEpisodeId(prisma, 't', 2, 3)).toBe('e2');
    expect(findFirst.mock.calls[0][0]).toEqual({
      where: { titleId: 't', season: { number: 2 }, number: { lt: 3 } },
      orderBy: { number: 'desc' },
      select: { id: true },
    });
  });

  it('falls back to the last episode of an earlier season', async () => {
    const { prisma, findFirst } = fake();
    findFirst.mockResolvedValueOnce(null).mockResolvedValueOnce({ id: 's1e10' });
    expect(await findPreviousEpisodeId(prisma, 't', 2, 1)).toBe('s1e10');
    expect(findFirst.mock.calls[1][0]).toEqual({
      where: { titleId: 't', season: { number: { lt: 2 } } },
      orderBy: [{ season: { number: 'desc' } }, { number: 'desc' }],
      select: { id: true },
    });
  });

  it('returns null at the first episode', async () => {
    const { prisma, findFirst } = fake();
    findFirst.mockResolvedValue(null);
    expect(await findPreviousEpisodeId(prisma, 't', 1, 1)).toBeNull();
  });
});

describe('findNextEpisodeId', () => {
  it('returns the next episode in the same season', async () => {
    const { prisma, findFirst } = fake();
    findFirst.mockResolvedValueOnce({ id: 'e4' });
    expect(await findNextEpisodeId(prisma, 't', 2, 3)).toBe('e4');
    expect(findFirst.mock.calls[0][0]).toEqual({
      where: { titleId: 't', season: { number: 2 }, number: { gt: 3 } },
      orderBy: { number: 'asc' },
      select: { id: true },
    });
  });

  it('falls back to the first episode of the next season, else null', async () => {
    const { prisma, findFirst } = fake();
    findFirst.mockResolvedValueOnce(null).mockResolvedValueOnce({ id: 's3e1' });
    expect(await findNextEpisodeId(prisma, 't', 2, 9)).toBe('s3e1');
    expect(findFirst.mock.calls[1][0]).toEqual({
      where: { titleId: 't', season: { number: { gt: 2 } } },
      orderBy: [{ season: { number: 'asc' } }, { number: 'asc' }],
      select: { id: true },
    });
    findFirst.mockReset();
    findFirst.mockResolvedValue(null);
    expect(await findNextEpisodeId(prisma, 't', 9, 9)).toBeNull();
  });
});
