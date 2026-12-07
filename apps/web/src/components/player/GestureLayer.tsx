'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { cn } from '@/lib/format';
import { PlayerGestureRecognizer, type GestureAction, type SwipeSide } from '@/lib/player-gestures';

export interface GestureLayerProps {
  isLive: boolean;
  /** True only inside the Android app, where volume and brightness can really be changed. */
  swipesEnabled: boolean;
  /** Level meter for an active volume/brightness swipe; level is 0..1. */
  meter: { side: SwipeSide; level: number } | null;
  /** Shows the "2×" pill while a tap-and-hold is playing fast. */
  fastForwarding: boolean;
  onGesture(action: GestureAction): void;
  /** A finger has landed: the player refreshes the phone's volume/brightness before any swipe can start. */
  onTouchDown?(): void;
  /** A desktop mouse click: play/pause, exactly as before the touch gestures existed. */
  onMouseClick(): void;
}

const RIPPLE_MS = 700;

/**
 * The touch surface between the video and the controls. It only translates pointer events into
 * recogniser calls and draws feedback; every rule lives in PlayerGestureRecognizer.
 */
export function GestureLayer({
  isLive,
  swipesEnabled,
  meter,
  fastForwarding,
  onGesture,
  onTouchDown,
  onMouseClick,
}: GestureLayerProps) {
  const layerRef = useRef<HTMLDivElement>(null);
  const recognizerRef = useRef<PlayerGestureRecognizer | null>(null);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const lastPointerType = useRef('mouse');
  const onGestureRef = useRef(onGesture);
  const onMouseClickRef = useRef(onMouseClick);
  const onTouchDownRef = useRef(onTouchDown);
  const [ripple, setRipple] = useState<{ side: SwipeSide; total: number } | null>(null);

  useEffect(() => {
    onGestureRef.current = onGesture;
    onMouseClickRef.current = onMouseClick;
    onTouchDownRef.current = onTouchDown;
  });

  if (!recognizerRef.current) {
    recognizerRef.current = new PlayerGestureRecognizer({ width: 0, height: 0, isLive, swipesEnabled });
  }
  const recognizer = recognizerRef.current;

  /** Deliver actions, then re-arm the one timer for whatever the recogniser is waiting on next. */
  const run = useCallback(
    function run(actions: GestureAction[]) {
      for (const action of actions) {
        if (action.type === 'seek') setRipple({ side: action.side, total: action.streakTotalSec });
        onGestureRef.current(action);
      }
      if (timerRef.current) clearTimeout(timerRef.current);
      timerRef.current = null;
      const deadline = recognizer.nextDeadline();
      if (deadline !== null) {
        timerRef.current = setTimeout(() => run(recognizer.tick(performance.now())), Math.max(0, deadline - performance.now()));
      }
    },
    [recognizer],
  );

  useEffect(() => {
    recognizer.setEnv({ isLive, swipesEnabled });
  }, [recognizer, isLive, swipesEnabled]);

  useEffect(() => {
    const el = layerRef.current;
    if (!el) return;
    const measure = () => {
      const rect = el.getBoundingClientRect();
      recognizer.setEnv({ width: rect.width, height: rect.height });
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    return () => {
      observer.disconnect();
      if (timerRef.current) clearTimeout(timerRef.current);
      // Ends a hold or swipe that is still active so 2× or a meter never outlives the player.
      for (const action of recognizer.cancel(performance.now())) onGestureRef.current(action);
    };
  }, [recognizer]);

  useEffect(() => {
    if (!ripple) return;
    const id = setTimeout(() => setRipple(null), RIPPLE_MS);
    return () => clearTimeout(id);
  }, [ripple]);

  const sample = (e: React.PointerEvent<HTMLDivElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    return { id: e.pointerId, x: e.clientX - rect.left, y: e.clientY - rect.top, t: performance.now() };
  };

  return (
    <div
      ref={layerRef}
      data-gesture-layer
      className="absolute inset-0 z-10 touch-none select-none"
      onPointerDown={(e) => {
        lastPointerType.current = e.pointerType;
        if (e.pointerType !== 'touch') return;
        try {
          e.currentTarget.setPointerCapture(e.pointerId);
        } catch {
          /* pointer already gone */
        }
        onTouchDownRef.current?.();
        run(recognizer.down(sample(e)));
      }}
      onPointerMove={(e) => {
        if (e.pointerType === 'touch') run(recognizer.move(sample(e)));
      }}
      onPointerUp={(e) => {
        if (e.pointerType === 'touch') run(recognizer.up(sample(e)));
      }}
      onPointerCancel={(e) => {
        if (e.pointerType === 'touch') run(recognizer.cancel(performance.now()));
      }}
      // Stops the browser replaying a touch as mouse events (mousemove, then click) a moment later.
      // On live the tap shows the controls at once, and that late click would otherwise land on
      // whichever control appeared under the finger.
      onTouchEnd={(e) => e.preventDefault()}
      // A touch also produces a synthetic click; only a real mouse click means play/pause.
      onClick={() => {
        if (lastPointerType.current !== 'touch') onMouseClickRef.current();
      }}
      onContextMenu={(e) => e.preventDefault()}
    >
      {ripple && (
        <div
          key={ripple.total}
          className={cn(
            'pointer-events-none absolute inset-y-0 flex w-1/3 items-center justify-center bg-bone/10 text-bone',
            ripple.side === 'left' ? 'left-0 rounded-r-[100%]' : 'right-0 rounded-l-[100%]',
          )}
        >
          <span className="label-mono text-lg font-semibold drop-shadow">
            {ripple.side === 'left' ? `◀◀ ${ripple.total} s` : `${ripple.total} s ▶▶`}
          </span>
        </div>
      )}

      {fastForwarding && (
        <div className="pointer-events-none absolute top-6 left-1/2 -translate-x-1/2 bg-night/70 px-4 py-1.5 backdrop-blur">
          <span className="label-mono font-semibold text-bone">2× ▶▶</span>
        </div>
      )}

      {meter && (
        <div
          className={cn(
            'pointer-events-none absolute top-1/2 flex -translate-y-1/2 flex-col items-center gap-2',
            meter.side === 'left' ? 'left-8' : 'right-8',
          )}
        >
          <span className="label-mono text-xs text-bone drop-shadow">{meter.side === 'left' ? 'Brightness' : 'Volume'}</span>
          <div className="relative h-40 w-2 overflow-hidden rounded-full bg-bone/25">
            <div className="absolute inset-x-0 bottom-0 bg-brass-hot" style={{ height: `${Math.round(meter.level * 100)}%` }} />
          </div>
          <span className="label-mono text-xs tabular-nums text-bone drop-shadow">{Math.round(meter.level * 100)}%</span>
        </div>
      )}
    </div>
  );
}
