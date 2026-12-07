import { describe, expect, it } from 'vitest';
import { timeFromPointer } from './scrub';

const rect = { left: 50, width: 200 };

describe('timeFromPointer', () => {
  it('maps the middle to half the duration', () => {
    expect(timeFromPointer(150, rect, 100)).toBe(50);
  });

  it('clamps past both ends', () => {
    expect(timeFromPointer(0, rect, 100)).toBe(0);
    expect(timeFromPointer(400, rect, 100)).toBe(100);
  });

  it('is 0 with no duration or width, never NaN', () => {
    expect(timeFromPointer(150, rect, 0)).toBe(0);
    expect(timeFromPointer(150, { left: 50, width: 0 }, 100)).toBe(0);
    expect(timeFromPointer(150, rect, Number.NaN)).toBe(0);
  });
});
