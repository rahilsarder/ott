interface Timed {
  startTime: number;
  endTime: number;
}

/** Each cue's times as the file had them. */
const originals = new WeakMap<Timed, Timed>();

/** Shifts cues by `offset` seconds from their original times; positive shows them later. */
export function shiftCues(cues: Iterable<Timed>, offset: number): void {
  // A copy first: changing a time reorders a live TextTrackCueList under the loop.
  for (const cue of Array.from(cues)) {
    const from = originals.get(cue) ?? { startTime: cue.startTime, endTime: cue.endTime };
    originals.set(cue, from);
    const start = Math.max(0, from.startTime + offset);
    const end = Math.max(0, from.endTime + offset);
    if (cue.startTime !== start) cue.startTime = start;
    if (cue.endTime !== end) cue.endTime = end;
  }
}

export function formatOffset(seconds: number): string {
  if (seconds === 0) return '0 s';
  return `${seconds > 0 ? '+' : '−'}${Math.abs(seconds).toFixed(1)} s`;
}
