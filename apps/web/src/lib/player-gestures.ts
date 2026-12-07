// Pure touch-gesture rules for the video player: pointer events and a clock go in, intents come out.
// No DOM and no timers here — the caller owns the clock (see GestureLayer) so every rule is unit-tested.

export const GESTURE_TIMINGS = {
  doubleTapMs: 300,
  streakMs: 700,
  holdMs: 500,
  moveSlopPx: 12,
  edgeGuardXPx: 24,
  edgeGuardTopPx: 48,
  sideFraction: 0.4,
  swipeRangeFraction: 0.6,
  seekStepSec: 10,
} as const;

export type SwipeSide = 'left' | 'right';

export type GestureAction =
  | { type: 'toggleControls' }
  | { type: 'seek'; side: SwipeSide; deltaSec: number; streakTotalSec: number }
  | { type: 'holdStart' }
  | { type: 'holdEnd' }
  | { type: 'swipeStart'; side: SwipeSide }
  /** Cumulative since the swipe started; finger up is positive. Not clamped. */
  | { type: 'swipeMove'; side: SwipeSide; deltaFraction: number }
  | { type: 'swipeEnd'; side: SwipeSide };

export interface GestureEnv {
  width: number;
  height: number;
  isLive: boolean;
  swipesEnabled: boolean;
}

/** x/y are relative to the gesture layer, t is a millisecond clock. */
export interface PointerSample {
  id: number;
  x: number;
  y: number;
  t: number;
}

type Zone = 'left' | 'centre' | 'right';

// pressing: finger down, may still become a tap, hold or swipe. inert: this press does nothing
// (edge start, horizontal drag, second finger) but still has to be lifted before the next one.
type Mode = 'pressing' | 'holding' | 'swiping' | 'inert';

interface Press {
  id: number;
  mode: Mode;
  startX: number;
  startY: number;
  holdAt: number;
  swipeSide: SwipeSide | null;
}

export class PlayerGestureRecognizer {
  private env: GestureEnv;
  private press: Press | null = null;
  private pending: { zone: Zone; due: number } | null = null;
  private streak: { side: SwipeSide; lastUpT: number; total: number } | null = null;

  constructor(env: GestureEnv) {
    this.env = { ...env };
  }

  setEnv(env: Partial<GestureEnv>): void {
    this.env = { ...this.env, ...env };
  }

  down(p: PointerSample): GestureAction[] {
    const out = this.tick(p.t);
    if (this.press) {
      // A second finger: end whatever the first one was doing and ignore the rest of this gesture.
      out.push(...this.endActive());
      this.press.mode = 'inert';
      return out;
    }
    const { width } = this.env;
    const T = GESTURE_TIMINGS;
    const guarded = p.x < T.edgeGuardXPx || p.x > width - T.edgeGuardXPx || p.y < T.edgeGuardTopPx;
    this.press = {
      id: p.id,
      mode: guarded ? 'inert' : 'pressing',
      startX: p.x,
      startY: p.y,
      holdAt: p.t + T.holdMs,
      swipeSide: null,
    };
    return out;
  }

  move(p: PointerSample): GestureAction[] {
    const out = this.tick(p.t);
    const press = this.press;
    if (!press || press.id !== p.id || press.mode === 'inert' || press.mode === 'holding') return out;

    if (press.mode === 'swiping') {
      out.push({ type: 'swipeMove', side: press.swipeSide!, deltaFraction: this.fractionFor(press, p.y) });
      return out;
    }

    const dx = p.x - press.startX;
    const dy = p.y - press.startY;
    if (Math.hypot(dx, dy) <= GESTURE_TIMINGS.moveSlopPx) return out;

    if (this.env.swipesEnabled && Math.abs(dy) > Math.abs(dx)) {
      press.mode = 'swiping';
      press.swipeSide = press.startX < this.env.width / 2 ? 'left' : 'right';
      out.push({ type: 'swipeStart', side: press.swipeSide });
      out.push({ type: 'swipeMove', side: press.swipeSide, deltaFraction: this.fractionFor(press, p.y) });
    } else {
      press.mode = 'inert';
    }
    return out;
  }

  up(p: PointerSample): GestureAction[] {
    const out = this.tick(p.t);
    const press = this.press;
    if (!press || press.id !== p.id) return out;
    this.press = null;

    switch (press.mode) {
      case 'holding':
        out.push({ type: 'holdEnd' });
        break;
      case 'swiping':
        out.push({ type: 'swipeEnd', side: press.swipeSide! });
        break;
      case 'pressing':
        out.push(...this.tapped(press.startX, p.t));
        break;
      case 'inert':
        break;
    }
    return out;
  }

  /** pointercancel or unmount: end whatever is active and forget everything. */
  cancel(_t: number): GestureAction[] {
    const out = this.endActive();
    this.press = null;
    this.pending = null;
    this.streak = null;
    return out;
  }

  /** Fires whatever is due at time `t`: the hold, and a single tap that no second tap followed. */
  tick(t: number): GestureAction[] {
    const out: GestureAction[] = [];
    if (this.pending && t >= this.pending.due) {
      this.pending = null;
      out.push({ type: 'toggleControls' });
    }
    const press = this.press;
    if (press && press.mode === 'pressing' && !this.env.isLive && t >= press.holdAt) {
      press.mode = 'holding';
      this.pending = null;
      this.streak = null;
      out.push({ type: 'holdStart' });
    }
    return out;
  }

  /** When tick() must next run, or null if nothing is waiting. */
  nextDeadline(): number | null {
    const times: number[] = [];
    if (this.pending) times.push(this.pending.due);
    if (this.press?.mode === 'pressing' && !this.env.isLive) times.push(this.press.holdAt);
    return times.length ? Math.min(...times) : null;
  }

  private endActive(): GestureAction[] {
    const press = this.press;
    if (!press) return [];
    if (press.mode === 'holding') return [{ type: 'holdEnd' }];
    if (press.mode === 'swiping') return [{ type: 'swipeEnd', side: press.swipeSide! }];
    return [];
  }

  private fractionFor(press: Press, y: number): number {
    const range = this.env.height * GESTURE_TIMINGS.swipeRangeFraction;
    return range > 0 ? (press.startY - y) / range : 0;
  }

  private zoneOf(x: number): Zone {
    const { width } = this.env;
    if (width <= 0) return 'centre';
    const f = x / width;
    if (f < GESTURE_TIMINGS.sideFraction) return 'left';
    if (f > 1 - GESTURE_TIMINGS.sideFraction) return 'right';
    return 'centre';
  }

  private tapped(x: number, t: number): GestureAction[] {
    // Live has no seeking, so there is nothing to wait for a second tap about.
    if (this.env.isLive) return [{ type: 'toggleControls' }];

    const zone = this.zoneOf(x);
    const T = GESTURE_TIMINGS;

    if (this.streak && zone !== 'centre' && zone === this.streak.side && t - this.streak.lastUpT <= T.streakMs) {
      this.streak.lastUpT = t;
      this.streak.total += T.seekStepSec;
      this.pending = null;
      return [this.seekAction(zone, this.streak.total)];
    }
    this.streak = null;

    if (this.pending && this.pending.zone === zone && t <= this.pending.due) {
      this.pending = null;
      if (zone === 'centre') return [{ type: 'toggleControls' }];
      this.streak = { side: zone, lastUpT: t, total: T.seekStepSec };
      return [this.seekAction(zone, T.seekStepSec)];
    }

    this.pending = { zone, due: t + T.doubleTapMs };
    return [];
  }

  private seekAction(side: SwipeSide, streakTotalSec: number): GestureAction {
    const step = GESTURE_TIMINGS.seekStepSec;
    return { type: 'seek', side, deltaSec: side === 'right' ? step : -step, streakTotalSec };
  }
}
