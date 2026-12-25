import type { ContinueItem } from '@ott/shared';

type Resumable = Pick<ContinueItem, 'label' | 'positionSec' | 'durationSec'> & { title: { name: string } };

/** "S2 E4 · 57 min left", or just the time left for a movie. */
export function resumeLabel({ label, title, positionSec, durationSec }: Resumable): string {
  if (label.includes('left')) return label;
  const left = `${Math.max(1, Math.round((durationSec - positionSec) / 60))} min left`;
  return label === title.name ? left : `${label} · ${left}`;
}
