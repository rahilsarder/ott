/** Seconds into the video for a finger at `clientX` on a timeline whose box is `rect`. Clamped; 0 when unknown. */
export function timeFromPointer(clientX: number, rect: { left: number; width: number }, duration: number): number {
  if (!Number.isFinite(duration) || duration <= 0 || !Number.isFinite(rect.width) || rect.width <= 0) return 0;
  const fraction = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
  return fraction * duration;
}
