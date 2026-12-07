import { beforeEach, describe, expect, it } from 'vitest';
import { PlayerGestureRecognizer, type GestureAction } from './player-gestures';

const ENV = { width: 1000, height: 500, isLive: false, swipesEnabled: true };
const toggle = { type: 'toggleControls' } as const;

let r: PlayerGestureRecognizer;
beforeEach(() => {
  r = new PlayerGestureRecognizer({ ...ENV });
});

function tap(x: number, t: number, y = 250): GestureAction[] {
  return [...r.down({ id: 1, x, y, t }), ...r.up({ id: 1, x, y, t: t + 50 })];
}

describe('taps', () => {
  it('single tap toggles controls after the double-tap window', () => {
    expect(tap(500, 0)).toEqual([]);
    expect(r.nextDeadline()).toBe(350);
    expect(r.tick(349)).toEqual([]);
    expect(r.tick(350)).toEqual([toggle]);
  });

  it('double tap on the right seeks forward', () => {
    tap(900, 0);
    expect(tap(900, 150)).toEqual([{ type: 'seek', side: 'right', deltaSec: 10, streakTotalSec: 10 }]);
    expect(r.tick(2000)).toEqual([]);
  });

  it('double tap on the left seeks back', () => {
    tap(100, 0);
    expect(tap(100, 150)).toEqual([{ type: 'seek', side: 'left', deltaSec: -10, streakTotalSec: 10 }]);
  });

  it('taps during a streak keep adding', () => {
    tap(900, 0);
    tap(900, 150);
    expect(tap(900, 500)).toEqual([{ type: 'seek', side: 'right', deltaSec: 10, streakTotalSec: 20 }]);
    expect(tap(900, 1100)).toEqual([{ type: 'seek', side: 'right', deltaSec: 10, streakTotalSec: 30 }]);
    expect(tap(900, 2600)).toEqual([]);
    expect(r.tick(2950)).toEqual([toggle]);
  });

  it('a tap on the other side ends the streak', () => {
    tap(900, 0);
    tap(900, 150);
    expect(tap(100, 400)).toEqual([]);
    expect(r.tick(750)).toEqual([toggle]);
  });

  it('centre double tap toggles controls once', () => {
    tap(500, 0);
    expect(tap(500, 150)).toEqual([toggle]);
    expect(r.tick(2000)).toEqual([]);
  });

  it('live: a tap toggles immediately and never seeks', () => {
    r.setEnv({ isLive: true });
    expect(tap(900, 0)).toEqual([toggle]);
    expect(tap(900, 150)).toEqual([toggle]);
  });
});

describe('hold', () => {
  it('plays fast until release', () => {
    r.down({ id: 1, x: 500, y: 250, t: 0 });
    expect(r.tick(499)).toEqual([]);
    expect(r.tick(500)).toEqual([{ type: 'holdStart' }]);
    expect(r.move({ id: 1, x: 600, y: 250, t: 600 })).toEqual([]);
    expect(r.up({ id: 1, x: 600, y: 250, t: 900 })).toEqual([{ type: 'holdEnd' }]);
  });

  it('hold release emits no tap', () => {
    r.down({ id: 1, x: 500, y: 250, t: 0 });
    r.tick(500);
    r.up({ id: 1, x: 500, y: 250, t: 900 });
    expect(r.tick(5000)).toEqual([]);
    expect(r.nextDeadline()).toBeNull();
  });

  it('live: no hold', () => {
    r.setEnv({ isLive: true });
    r.down({ id: 1, x: 500, y: 250, t: 0 });
    expect(r.tick(600)).toEqual([]);
    expect(r.up({ id: 1, x: 500, y: 250, t: 700 })).toEqual([toggle]);
  });

  it('second pointer ends a hold', () => {
    r.down({ id: 1, x: 500, y: 250, t: 0 });
    r.tick(500);
    expect(r.down({ id: 2, x: 700, y: 250, t: 600 })).toEqual([{ type: 'holdEnd' }]);
    expect(r.up({ id: 2, x: 700, y: 250, t: 700 })).toEqual([]);
    expect(r.up({ id: 1, x: 500, y: 250, t: 800 })).toEqual([]);
    expect(r.tick(5000)).toEqual([]);
  });
});

describe('swipes', () => {
  it('on the right reports volume-side movement', () => {
    r.down({ id: 1, x: 800, y: 300, t: 0 });
    expect(r.move({ id: 1, x: 800, y: 280, t: 50 })).toEqual([
      { type: 'swipeStart', side: 'right' },
      { type: 'swipeMove', side: 'right', deltaFraction: 20 / 300 },
    ]);
    expect(r.move({ id: 1, x: 800, y: 150, t: 100 })).toEqual([
      { type: 'swipeMove', side: 'right', deltaFraction: 0.5 },
    ]);
    expect(r.up({ id: 1, x: 800, y: 150, t: 150 })).toEqual([{ type: 'swipeEnd', side: 'right' }]);
  });

  it('on the left is the brightness side', () => {
    r.down({ id: 1, x: 200, y: 300, t: 0 });
    expect(r.move({ id: 1, x: 200, y: 280, t: 50 })[0]).toEqual({ type: 'swipeStart', side: 'left' });
  });

  it('emits no tap and never a hold', () => {
    r.down({ id: 1, x: 800, y: 300, t: 0 });
    r.move({ id: 1, x: 800, y: 280, t: 50 });
    expect(r.tick(600)).toEqual([]);
    r.up({ id: 1, x: 800, y: 280, t: 700 });
    expect(r.tick(5000)).toEqual([]);
  });

  it('disabled: a vertical drag does nothing', () => {
    r.setEnv({ swipesEnabled: false });
    expect(r.down({ id: 1, x: 800, y: 300, t: 0 })).toEqual([]);
    expect(r.move({ id: 1, x: 800, y: 260, t: 50 })).toEqual([]);
    expect(r.up({ id: 1, x: 800, y: 260, t: 100 })).toEqual([]);
    expect(r.tick(5000)).toEqual([]);
  });

  it('a mostly horizontal drag is ignored', () => {
    expect(r.down({ id: 1, x: 500, y: 250, t: 0 })).toEqual([]);
    expect(r.move({ id: 1, x: 530, y: 255, t: 50 })).toEqual([]);
    expect(r.up({ id: 1, x: 530, y: 255, t: 100 })).toEqual([]);
    expect(r.tick(5000)).toEqual([]);
  });

  it('cancel ends a swipe', () => {
    r.down({ id: 1, x: 800, y: 300, t: 0 });
    r.move({ id: 1, x: 800, y: 280, t: 50 });
    expect(r.cancel(60)).toEqual([{ type: 'swipeEnd', side: 'right' }]);
  });
});

describe('edge guards', () => {
  it('ignores presses that start at the left/right edge', () => {
    expect(r.down({ id: 1, x: 10, y: 250, t: 0 })).toEqual([]);
    expect(r.up({ id: 1, x: 10, y: 250, t: 50 })).toEqual([]);
    expect(r.tick(5000)).toEqual([]);
    expect(r.down({ id: 1, x: 990, y: 250, t: 6000 })).toEqual([]);
    expect(r.up({ id: 1, x: 990, y: 250, t: 6050 })).toEqual([]);
    expect(r.tick(9000)).toEqual([]);
  });

  it('ignores presses that start at the top edge', () => {
    expect(r.down({ id: 1, x: 500, y: 20, t: 0 })).toEqual([]);
    expect(r.up({ id: 1, x: 500, y: 20, t: 50 })).toEqual([]);
    expect(r.tick(5000)).toEqual([]);
  });
});
