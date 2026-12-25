import { describe, expect, it } from 'vitest';
import { resumeLabel } from './resume-label';

const item = (label: string) => ({ label, title: { name: 'Heat' }, positionSec: 2000, durationSec: 5400 });

describe('resumeLabel', () => {
  it('gives time left for a movie, whose label only repeats its name', () => {
    expect(resumeLabel(item('Heat'))).toBe('57 min left');
  });

  it('keeps the episode label and adds time left', () => {
    expect(resumeLabel(item('S2 E4'))).toBe('S2 E4 · 57 min left');
  });

  it('does not repeat time left when the label already has it', () => {
    expect(resumeLabel(item('S2 E4 · 57 min left'))).toBe('S2 E4 · 57 min left');
  });
});
