import { describe, expect, it } from 'vitest';
import { withRecent } from './recent-searches';

describe('withRecent', () => {
  it('puts the newest search first', () => {
    expect(withRecent(['heat'], 'ronin')).toEqual(['ronin', 'heat']);
  });

  it('moves a repeat to the front instead of listing it twice, ignoring case', () => {
    expect(withRecent(['ronin', 'Heat'], 'heat')).toEqual(['heat', 'ronin']);
  });

  it('trims, and ignores anything too short to search for', () => {
    expect(withRecent(['heat'], '  a ')).toEqual(['heat']);
    expect(withRecent([], '  ronin ')).toEqual(['ronin']);
  });

  it('keeps six', () => {
    expect(withRecent(['a1', 'a2', 'a3', 'a4', 'a5', 'a6'], 'b1')).toEqual(['b1', 'a1', 'a2', 'a3', 'a4', 'a5']);
  });
});
