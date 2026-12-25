import { describe, expect, it } from 'vitest';
import { formatOffset, shiftCues } from './subtitle-offset';

const cue = (startTime: number, endTime: number) => ({ startTime, endTime });

describe('shiftCues', () => {
  it('moves cues later or earlier', () => {
    const cues = [cue(10, 12)];
    shiftCues(cues, 0.5);
    expect(cues[0]).toEqual({ startTime: 10.5, endTime: 12.5 });
  });

  it('measures from the original times, so repeating or resetting never drifts', () => {
    const cues = [cue(10, 12)];
    shiftCues(cues, 1);
    shiftCues(cues, 1);
    expect(cues[0]).toEqual({ startTime: 11, endTime: 13 });
    shiftCues(cues, 0);
    expect(cues[0]).toEqual({ startTime: 10, endTime: 12 });
  });

  it('does not go before the start of the video, and can come back', () => {
    const cues = [cue(0.2, 1)];
    shiftCues(cues, -0.5);
    expect(cues[0]).toEqual({ startTime: 0, endTime: 0.5 });
    shiftCues(cues, 0);
    expect(cues[0]).toEqual({ startTime: 0.2, endTime: 1 });
  });
});

describe('formatOffset', () => {
  it('signs the number of seconds', () => {
    expect([formatOffset(0), formatOffset(0.5), formatOffset(-1)]).toEqual(['0 s', '+0.5 s', '−1.0 s']);
  });
});
