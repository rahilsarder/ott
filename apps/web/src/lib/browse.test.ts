import { describe, expect, it } from 'vitest';
import { rowBuckets } from './browse';

const buckets = ['en', 'hi', 'bn', 'te', 'ta'].map((value) => ({ value, label: value, count: 1 }));
const values = (list: { value: string }[]) => list.map((b) => b.value);

describe('rowBuckets', () => {
  it('takes the first few in the server order', () => {
    expect(values(rowBuckets(buckets, [], 3))).toEqual(['en', 'hi', 'bn']);
  });

  it('keeps a picked one visible even when it is further down', () => {
    expect(values(rowBuckets(buckets, ['ta'], 3))).toEqual(['en', 'hi', 'bn', 'ta']);
  });

  it('does not list a picked one twice', () => {
    expect(values(rowBuckets(buckets, ['hi'], 3))).toEqual(['en', 'hi', 'bn']);
  });
});
