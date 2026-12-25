import type { FacetBucket } from '@ott/shared';

export type FacetKey = 'type' | 'genre' | 'language';

/** The chips worth a place in the row above the grid: the biggest, plus whatever is picked. */
export function rowBuckets(buckets: FacetBucket[], selected: string[], max: number): FacetBucket[] {
  return buckets.filter((bucket, index) => index < max || selected.includes(bucket.value));
}
