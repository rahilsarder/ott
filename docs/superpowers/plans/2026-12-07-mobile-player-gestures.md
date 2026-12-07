# Mobile Player Gestures Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** YouTube-style touch controls in the web player (double-tap seek, hold for 2×, highlighted scrubbing, previous/next
episode buttons), plus real phone volume/brightness swipes when running inside the Android app.

**Architecture:** All gesture rules live in a pure, DOM-free recogniser (`apps/web/src/lib/player-gestures.ts`) that a thin
React layer feeds with pointer events. Volume and brightness go through a small Capacitor plugin in `apps/mobile`, reached
from the web page via the bridge Capacitor already injects (`window.Capacitor.nativePromise`). The API adds
`previousEpisodeId` next to the existing `nextEpisodeId`.

**Tech Stack:** Next.js 15 + React (web), Vitest `^3.0.7` (API, and newly web), NestJS + Prisma (API), Capacitor 8.6.3
Android (Java, JDK 21).

**Spec:** `docs/superpowers/specs/2026-12-07-mobile-player-gestures-design.md` — read it first; the Behaviour section is the
authority for every timing and zone value below.

## Global Constraints

- Touch only for gestures (`event.pointerType === 'touch'`); mouse keeps click-to-play/pause; keyboard shortcuts unchanged.
- Zones: left 40 % / centre 20 % / right 40 % for taps; left half / right half for swipes. Ignore pointers that start within 24 px of the left/right edge or 48 px of the top.
- Timings: double-tap window 300 ms; streak window 700 ms after the last seek tap; hold 500 ms; movement slop 12 px; seek step 10 s; full swipe range = 60 % of the layer height.
- Live (`session.isLive`): no seek, no 2×; a tap toggles controls immediately.
- 2× release restores the previous playback rate **and** the previous play/pause state.
- Native plugin name `DeviceControls`; methods `getState`, `setVolume({value})`, `setBrightness({value})`, `resetBrightness()`; all values 0..1. Volume = `AudioManager.STREAM_MUSIC` with flags `0` (no system panel). Brightness = the activity window's `screenBrightness`, reset to `BRIGHTNESS_OVERRIDE_NONE` when the player unmounts.
- Volume/brightness swipes are off unless `window.Capacitor.isPluginAvailable('DeviceControls')` is true; the volume swipe is also off when the device reports fixed volume.
- The scrubber seeks once, on release; controls never auto-hide while scrubbing.
- Previous/next buttons: episodes only, greyed (disabled) when the id is null; navigate with `router.replace('/watch/episode/<id>')`.
- `apps/web` must not depend on `@capacitor/*`.
- Never commit `apps/tv/.../NetworkConfig.kt`, `.claude/launch.json`, `apps/tv/app/src/debug/`, `docs/superpowers/plans/2026-09-15-tv-browse.md`. Never touch `ops/deploy.sh` or `ops/nginx.conf`. Deploy nothing. Work on `main`; end commits with the session's `Co-Authored-By:` trailer.
- After any APK build `git status --porcelain apps/mobile` is empty. Gradle needs `JAVA_HOME=/opt/homebrew/opt/openjdk@21`, `ANDROID_HOME=/Users/rahil/Library/Android/sdk`.
- Rebuild `@ott/shared` (`pnpm --filter @ott/shared build`) **before** typechecking API or web — both read its `dist`.

## Review Focus

1. **A tap right after a hold or a swipe** must not also toggle the controls or seek. → Task 2 tests `hold release emits no tap` and `swipe emits no tap`.
2. **A second finger mid-gesture** (pinch, palm) ends a hold/swipe cleanly so 2× and the meter never stick. → Task 2 test `second pointer ends a hold`.
3. **Old APK or plain browser** (`window.Capacitor` missing, or present without the plugin) → swipes are simply off, no errors. → Task 3 tests `null without Capacitor` and `null when plugin unavailable`.
4. **Scrubbing at the very ends or before duration is known** (duration 0, finger past the bar) → clamped, never `NaN`. → Task 3 `timeFromPointer` tests.
5. **Leaving the player while brightness is overridden** (Back, next episode, app to background and back) → normal brightness outside the player. → Task 6 device check 6.

---

### Task 1: API — `previousEpisodeId`

**Files:**
- Create: `apps/api/src/playback/episode-neighbours.ts`
- Modify: `apps/api/src/playback/playback.service.ts` (remove private `findNextEpisodeId` at ~137-151; set both ids in the episode session ~96; `previousEpisodeId: null` for movie ~59 and channel ~128), `packages/shared/src/playback.ts` (add field after `nextEpisodeId`)
- Test: `apps/api/test/episode-neighbours.spec.ts`

**Interfaces:**
- Produces: `PlaybackSession.previousEpisodeId: string | null` (doc comment: "Present for series episodes; crosses season boundaries."). `findNextEpisodeId(prisma, titleId, seasonNumber, episodeNumber): Promise<string | null>` and `findPreviousEpisodeId(...same)`, where `prisma` is `Pick<PrismaService, 'episode'>`.

- [ ] **Step 1: Write the failing tests.** Fake `prisma = { episode: { findFirst: vi.fn() } }` cast `as never`; `mockResolvedValueOnce` per call.
  - `findPreviousEpisodeId returns the previous episode in the same season`: first call resolves `{ id: 'e2' }` → `'e2'`; first call's args equal `{ where: { titleId: 't', season: { number: 2 }, number: { lt: 3 } }, orderBy: { number: 'desc' }, select: { id: true } }`.
  - `findPreviousEpisodeId falls back to the last episode of an earlier season`: first `null`, second `{ id: 's1e10' }` → `'s1e10'`; second call's args equal `{ where: { titleId: 't', season: { number: { lt: 2 } } }, orderBy: [{ season: { number: 'desc' } }, { number: 'desc' }], select: { id: true } }`.
  - `findPreviousEpisodeId returns null at the first episode`: both `null` → `null`.
  - `findNextEpisodeId keeps its behaviour`: same pair of cases with `gt` / `'asc'` (args copied from the current private method).
- [ ] **Step 2:** `pnpm --filter @ott/api exec vitest run test/episode-neighbours.spec.ts` → FAIL (module not found).
- [ ] **Step 3:** Implement both functions in `episode-neighbours.ts` (move `findNextEpisodeId` verbatim, mirror it for previous); call them from `PlaybackService`; add the shared field.
- [ ] **Step 4:** `pnpm --filter @ott/shared build && pnpm --filter @ott/api exec vitest run && pnpm --filter @ott/api typecheck && pnpm --filter @ott/web typecheck` → all green.
- [ ] **Step 5: Commit** `feat(api): report the previous episode alongside the next`.

---

### Task 2: Web — test runner and the gesture recogniser

**Files:**
- Modify: `apps/web/package.json` (devDependency `"vitest": "^3.0.7"`, script `"test": "vitest run"`), root `package.json` (`"test": "pnpm --filter @ott/api --filter @ott/web --filter @ott/mobile test"`), `pnpm-lock.yaml`
- Create: `apps/web/vitest.config.ts` (`environment: 'node'`, `include: ['src/**/*.test.ts']`, alias `@` → `./src`), `apps/web/src/lib/player-gestures.ts`
- Test: `apps/web/src/lib/player-gestures.test.ts`

**Interfaces:**
- Produces (exported from `player-gestures.ts`):
  ```ts
  export const GESTURE_TIMINGS = { doubleTapMs: 300, streakMs: 700, holdMs: 500, moveSlopPx: 12,
    edgeGuardXPx: 24, edgeGuardTopPx: 48, sideFraction: 0.4, swipeRangeFraction: 0.6, seekStepSec: 10 } as const;
  export type SwipeSide = 'left' | 'right';
  export type GestureAction =
    | { type: 'toggleControls' }
    | { type: 'seek'; side: SwipeSide; deltaSec: number; streakTotalSec: number }
    | { type: 'holdStart' } | { type: 'holdEnd' }
    | { type: 'swipeStart'; side: SwipeSide }
    | { type: 'swipeMove'; side: SwipeSide; deltaFraction: number } // cumulative since start; finger up = positive
    | { type: 'swipeEnd'; side: SwipeSide };
  export interface GestureEnv { width: number; height: number; isLive: boolean; swipesEnabled: boolean }
  export interface PointerSample { id: number; x: number; y: number; t: number } // x/y relative to the layer, t in ms
  export class PlayerGestureRecognizer {
    constructor(env: GestureEnv);
    setEnv(env: Partial<GestureEnv>): void;
    down(p: PointerSample): GestureAction[];
    move(p: PointerSample): GestureAction[];
    up(p: PointerSample): GestureAction[];
    cancel(t: number): GestureAction[];        // pointercancel / unmount
    tick(t: number): GestureAction[];          // fires due timers (hold, pending single tap)
    nextDeadline(): number | null;             // when tick() must next run, or null
  }
  ```

- [ ] **Step 1: Add Vitest to `apps/web`** (`pnpm --filter @ott/web add -D vitest@^3.0.7`, config, scripts). `pnpm --filter @ott/web test` → "No test files found" (exit 1 is fine here).
- [ ] **Step 2: Write the failing tests.** `env = { width: 1000, height: 500, isLive: false, swipesEnabled: true }`; helper `tap(r, x, t)` = `down` at `(x, 250, t)` + `up` at `t + 50`, returning the concatenated actions.
  - `single tap toggles controls after the double-tap window`: `tap(r, 500, 0)` → `[]`; `tick(349)` → `[]`; `tick(350)` → `[{ type: 'toggleControls' }]`; `nextDeadline()` was `350` before that tick.
  - `double tap on the right seeks forward`: `tap(r, 900, 0)`, `tap(r, 900, 150)` → second returns `[{ type: 'seek', side: 'right', deltaSec: 10, streakTotalSec: 10 }]`; `tick(2000)` → `[]`.
  - `double tap on the left seeks back`: same on `x = 100` → `deltaSec: -10`, `streakTotalSec: 10`, `side: 'left'`.
  - `taps during a streak keep adding`: after the right double tap (last up at 200), `tap(r, 900, 500)` → seek with `streakTotalSec: 20`; `tap(r, 900, 1100)` → `streakTotalSec: 30`; `tap(r, 900, 2600)` → `[]` and `tick(2950)` → `[{ type: 'toggleControls' }]`.
  - `a tap on the other side ends the streak`: after the right double tap, `tap(r, 100, 400)` → `[]`; `tick(750)` → `[{ type: 'toggleControls' }]`.
  - `centre double tap toggles controls once`: `tap(r, 500, 0)`, `tap(r, 500, 150)` → `[{ type: 'toggleControls' }]`; `tick(2000)` → `[]`.
  - `live: a tap toggles immediately and never seeks`: `isLive: true`; `tap(r, 900, 0)` → `[toggleControls]`; `tap(r, 900, 150)` → `[toggleControls]`.
  - `hold plays fast until release`: `down(500,250,0)`; `tick(499)` → `[]`; `tick(500)` → `[{ type: 'holdStart' }]`; `move` by 100 px at 600 → `[]`; `up` at 900 → `[{ type: 'holdEnd' }]`.
  - `hold release emits no tap`: continuing the previous, `tick(5000)` → `[]`.
  - `live: no hold`: `isLive: true`; `down` at 0, `tick(600)` → `[]`; `up` at 700 → `[toggleControls]`.
  - `swipe on the right reports volume-side movement`: `down(800,300,0)`; `move(800,280,50)` → `[{ type: 'swipeStart', side: 'right' }, { type: 'swipeMove', side: 'right', deltaFraction: 20 / 300 }]`; `move(800,150,100)` → `[{ type: 'swipeMove', side: 'right', deltaFraction: 0.5 }]`; `up` → `[{ type: 'swipeEnd', side: 'right' }]`.
  - `swipe on the left is the brightness side`: same at `x = 200` → `side: 'left'`.
  - `swipe emits no tap`: after the swipe above, `tick(5000)` → `[]`; and `tick(600)` during the swipe never emits `holdStart`.
  - `swipes disabled: vertical drag does nothing`: `swipesEnabled: false`; down, move 40 px up, up → all `[]`, `tick(5000)` → `[]`.
  - `mostly horizontal drag is ignored`: `move` with `dx 30, dy 5` → `[]`; `up` → `[]`.
  - `edge starts are ignored`: `down` at `x = 10` → `[]` and its `up` → `[]`, `tick(5000)` → `[]`; same for `y = 20`.
  - `second pointer ends a hold`: hold active, `down({ id: 2, ... })` → `[{ type: 'holdEnd' }]`; later `up` of either pointer → `[]`.
  - `cancel ends a swipe`: mid-swipe `cancel(t)` → `[{ type: 'swipeEnd', side }]`.
- [ ] **Step 3:** `pnpm --filter @ott/web test` → the new tests FAIL (module not found).
- [ ] **Step 4: Implement `PlayerGestureRecognizer`.** One active pointer at a time; state is one of idle / pressing / holding / swiping / ignored, plus a pending-single-tap record `{ side, due }` and a streak record `{ side, lastUpT, total }`. Tap side from `x / width` against `sideFraction`; swipe side from `x < width / 2`. `deltaFraction = (startY - y) / (height * swipeRangeFraction)` (not clamped — the caller clamps the level).
- [ ] **Step 5:** `pnpm --filter @ott/web test` → all pass.
- [ ] **Step 6: Commit** `feat(web): add a tested touch gesture recogniser for the player`.

---

### Task 3: Web — native bridge wrapper and scrub maths

**Files:**
- Create: `apps/web/src/lib/native-device.ts`, `apps/web/src/lib/scrub.ts`
- Test: `apps/web/src/lib/native-device.test.ts`, `apps/web/src/lib/scrub.test.ts`

**Interfaces:**
- Produces:
  ```ts
  // native-device.ts
  export interface CapacitorLike {
    isPluginAvailable?(name: string): boolean;
    nativePromise?(plugin: string, method: string, options?: Record<string, unknown>): Promise<unknown>;
  }
  export interface DeviceState { volume: number; brightness: number; volumeControllable: boolean }
  export interface NativeDeviceControls {
    getState(): Promise<DeviceState>;
    setVolume(value: number): Promise<void>;
    setBrightness(value: number): Promise<void>;
    resetBrightness(): Promise<void>;
  }
  export function getNativeDeviceControls(host?: { Capacitor?: CapacitorLike }): NativeDeviceControls | null; // default host = globalThis
  export function createLatestValueSender(send: (value: number) => Promise<unknown>): (value: number) => void;
  // scrub.ts
  export function timeFromPointer(clientX: number, rect: { left: number; width: number }, duration: number): number;
  ```

- [ ] **Step 1: Write the failing tests.**
  - `null without Capacitor`: `getNativeDeviceControls({})` → `null`.
  - `null when plugin unavailable`: `{ Capacitor: { isPluginAvailable: () => false, nativePromise } }` → `null`, `nativePromise` never called.
  - `setVolume calls the DeviceControls plugin`: available host; `await c.setVolume(0.5)` → `nativePromise` called with `('DeviceControls', 'setVolume', { value: 0.5 })`.
  - `values are clamped to 0..1`: `setBrightness(1.4)` → `{ value: 1 }`; `setVolume(-0.2)` → `{ value: 0 }`.
  - `getState passes the plugin result through`: resolves `{ volume: 0.3, brightness: 0.7, volumeControllable: true }` → same object.
  - `latest value wins while a call is in flight`: `send` returns a promise you resolve manually; push `0.1`, `0.2`, `0.3`; resolve the first; await a tick → `send` called exactly twice, with `0.1` then `0.3`.
  - `timeFromPointer maps the middle to half the duration`: `(150, { left: 50, width: 200 }, 100)` → `50`.
  - `timeFromPointer clamps past both ends`: `clientX 0` → `0`; `clientX 400` → `100`.
  - `timeFromPointer is 0 with no duration or width`: `duration 0` → `0`; `width 0` → `0` (never `NaN`).
- [ ] **Step 2:** `pnpm --filter @ott/web test` → new tests FAIL.
- [ ] **Step 3: Implement both modules.** `getState` maps a rejected promise to `{ volume: 1, brightness: 0.5, volumeControllable: false }`; the setters swallow rejections (a failed native call must never break playback).
- [ ] **Step 4:** `pnpm --filter @ott/web test && pnpm --filter @ott/web typecheck` → green.
- [ ] **Step 5: Commit** `feat(web): add the native device bridge and scrub maths`.

---

### Task 4: Android — `DeviceControls` plugin

**Files:**
- Create: `apps/mobile/android/app/src/main/java/live/ihub/ottapp/DeviceControlsPlugin.java`
- Modify: `apps/mobile/android/app/src/main/java/live/ihub/ottapp/MainActivity.java` (`registerPlugin(DeviceControlsPlugin.class);` as the first line of `onCreate`, before `super.onCreate`)

**Interfaces:**
- Produces (JS side, via `window.Capacitor.nativePromise('DeviceControls', …)`):
  - `getState()` → `{ volume: number, brightness: number, volumeControllable: boolean }`. `volume = current / max` of `STREAM_MUSIC`; `brightness` = window `screenBrightness` when ≥ 0, else `Settings.System.SCREEN_BRIGHTNESS / 255f` (default 128 when unreadable); `volumeControllable = !audioManager.isVolumeFixed()`.
  - `setVolume({ value })` → `setStreamVolume(STREAM_MUSIC, Math.round(value * max), 0)`; resolves `{ volume }` (the stepped result).
  - `setBrightness({ value })` → on the UI thread, window `screenBrightness = max(0.01f, min(1f, value))`; resolves `{ brightness }`.
  - `resetBrightness()` → on the UI thread, `BRIGHTNESS_OVERRIDE_NONE`; resolves.
  - A missing/non-numeric `value` rejects with `"value must be a number between 0 and 1"`.

- [ ] **Step 1: Implement the plugin and register it.** Annotate `@CapacitorPlugin(name = "DeviceControls")`; `@PluginMethod` on all four; window work via `getActivity().runOnUiThread(...)` and resolve inside the runnable.
- [ ] **Step 2: Verify it compiles.** In `apps/mobile`: `npx cap sync android`, then in `apps/mobile/android`: `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ANDROID_HOME=/Users/rahil/Library/Android/sdk ./gradlew assembleDebug` → `BUILD SUCCESSFUL`. Then `git status --porcelain apps/mobile` shows only the two Java files.
- [ ] **Step 3: Commit** `feat(mobile): add a DeviceControls plugin for volume and brightness`.

(Behaviour is verified on the emulator in Task 6 — there is no Android unit-test harness in this project.)

---

### Task 5: Web — gesture layer, highlighted scrubber, episode buttons

**Files:**
- Create: `apps/web/src/components/player/GestureLayer.tsx`
- Modify: `apps/web/src/components/player/VideoPlayer.tsx`, `apps/web/src/components/player/PlayerControls.tsx`, `apps/web/src/components/icons.tsx` (add `PreviousEpisodeIcon`, `NextEpisodeIcon` — skip-previous/skip-next glyphs), `apps/web/src/app/watch/[kind]/[id]/page.tsx` (`<VideoPlayer key={`${session.kind}:${session.id}`} session={session} />`)

**Interfaces:**
- Consumes: Task 2 `PlayerGestureRecognizer`, `GestureAction`, `GESTURE_TIMINGS`; Task 3 `getNativeDeviceControls`, `createLatestValueSender`, `timeFromPointer`; Task 1 `session.previousEpisodeId`.
- Produces:
  ```ts
  // GestureLayer.tsx
  export interface GestureLayerProps {
    isLive: boolean;
    swipesEnabled: boolean;
    meter: { side: 'left' | 'right'; level: number } | null; // level 0..1, rendered as a vertical bar on that side
    fastForwarding: boolean;                                  // shows the "2× ▶▶" pill top-centre
    onGesture(action: GestureAction): void;
    onMouseClick(): void;                                     // desktop click → play/pause (today's behaviour)
  }
  // PlayerControls.tsx — new props
  onEpisode(id: string): void;
  onScrubbingChange(active: boolean): void;
  ```

- [ ] **Step 1: `GestureLayer`.** `absolute inset-0 z-10 touch-none select-none` between the `<video>` and the controls (controls stay `z-20`). Pointer handlers convert to `PointerSample` (x/y relative to the layer's rect, `t = performance.now()`) for `pointerType === 'touch'` only; `click` with a mouse calls `onMouseClick`. After every recogniser call, (re)schedule one `setTimeout` for `nextDeadline()` that calls `tick(performance.now())` (same clock as the pointer handlers). `ResizeObserver` keeps `setEnv({ width, height })` current. On unmount: clear the timer and `cancel()`. The ripple (for `seek` actions: "◀◀ N s" / "N s ▶▶" on that side, fades after ~600 ms) is local state here; forward every action to `onGesture`.
- [ ] **Step 2: Wire `VideoPlayer`.**
  - Remove `onClick={togglePlay}` from `<video>` and `onTouchStart={nudgeControls}` from the container; render `<GestureLayer>` instead with `onMouseClick={togglePlay}`.
  - `toggleControls`: if controls are showing, hide them (clear the idle timer); else `nudgeControls()`.
  - `seek` → `seekBy(deltaSec)`.
  - `holdStart`: remember `{ rate: video.playbackRate, paused: video.paused }` in a ref, set rate 2, play, hide controls, `fastForwarding = true`. `holdEnd`: restore rate and, if it had been paused, pause; `fastForwarding = false`.
  - Native: `const native = useMemo(() => getNativeDeviceControls(), [])`; on mount `getState()` into a ref; `swipesEnabled = native !== null`. `swipeStart` snapshots the baseline level for that side (left = brightness, right = volume); ignore right-side swipes when `!volumeControllable`. `swipeMove` → `level = clamp(baseline + deltaFraction, 0, 1)`, update `meter`, send through a `createLatestValueSender` per side. `swipeEnd` → hide the meter after ~600 ms and refresh state via `getState()`.
  - Unmount effect: `native?.resetBrightness()`.
  - Pass `onEpisode={(id) => router.replace(`/watch/episode/${id}`)}` and `onScrubbingChange` (while true, the idle timer must not hide controls) to `PlayerControls`.
- [ ] **Step 3: `PlayerControls` scrubber.** Replace the hover-only `<input type="range">` with a track `div` (`role="slider"`, `aria-label="Seek"`, `aria-valuemin/max/now`, `tabIndex={0}`) handling pointerdown/move/up with pointer capture: while dragging keep a local `previewTime` from `timeFromPointer`, draw progress from it, thicken the bar `h-1 → h-2`, show a round handle and a `formatClock(previewTime)` bubble above it; on pointerup call `onSeek(previewTime)` once and `onScrubbingChange(false)`. Mouse hover also shows the handle (no bubble). Live: unchanged (no scrubber).
- [ ] **Step 4: `PlayerControls` episode buttons.** When `session.kind === 'episode'`, render `PreviousEpisodeIcon` / `NextEpisodeIcon` buttons right after Play (labels "Previous episode" / "Next episode"); `disabled` + `opacity-40` when the id is null; click → `onEpisode(id)`. Below `sm`, hide the ±10 s buttons (double-tap replaces them on phones) so the bar fits a 360 px-wide screen.
- [ ] **Step 5: Verify.** `pnpm --filter @ott/shared build && pnpm --filter @ott/web typecheck && pnpm --filter @ott/web test` → green. Then the desktop browser check with the local stack from Task 6 Step 1 (Claude browser pane is fine): mouse click still plays/pauses; dragging the scrubber shows the bubble and seeks once on release; episode buttons appear on an episode and are greyed at the ends; a movie shows none.
- [ ] **Step 6: Commit** `feat(web): YouTube-style touch gestures, highlighted scrubbing and episode buttons in the player`.

---

### Task 6: Emulator verification and report

No code changes unless a check fails (then fix test-first where a test can reach it, re-run the affected task's tests, commit).

- [ ] **Step 1: Local stack (stand-in for a box).** From the repo root, in the background:
  - API: `LOCAL_UPLOAD_DIR=$TMPDIR/ott-uploads PUBLIC_ASSET_BASE_URL=http://localhost:8080/uploads pnpm --filter @ott/api exec nest start`
  - Web (separate dist dir so the user's `.next` is untouched): `NEXT_DIST_DIR=.next-check NEXT_PUBLIC_API_URL=http://localhost:8080/api pnpm --filter @ott/web exec next build`, then the same env with `next start -p 3001`.
  - One-origin proxy on `127.0.0.1:8080`: a ~25-line Node `http` script in `$TMPDIR` that sends `/api*` and `/uploads/*` to `:4000` and everything else to `:3001` (pipe request/response, pass headers through).
  - `curl -s -o /dev/null -w "%{http_code}" localhost:8080/` → `200`.
- [ ] **Step 2: Build and install an inspectable APK.** `export KEYSTORE_PASSWORD=test-pass-123`; `bash apps/mobile/scripts/create-keystore.sh $TMPDIR/gest-test.p12 revera`; then `DEBUG_WEBVIEW=1 APP_ID=live.ihub.revera APP_NAME=Revera SERVER_URL=http://localhost:8080 VERSION_CODE=10 VERSION_NAME=1.1.0 KEYSTORE_PATH=$TMPDIR/gest-test.p12 KEY_ALIAS=revera OUT_DIR=$TMPDIR/gest-out bash apps/mobile/scripts/build-android.sh` → exit 0, output never contains the password, `git status --porcelain apps/mobile` empty. Boot `Medium_Phone_API_36.0` with **`-dns-server 8.8.8.8,1.1.1.1`** (its default DNS forwarder breaks stream playback), `adb -e reverse tcp:8080 tcp:8080`, install, launch, open an episode of a series with ≥ 3 episodes and start playback.
- [ ] **Step 3: Drive touches precisely.** `adb shell input tap` is too slow for a 300 ms double tap: attach Chrome DevTools Protocol (`adb -e forward tcp:9222 localabstract:webview_devtools_remote_<pid>`) and send `Input.dispatchTouchEvent` (`touchStart` / `touchMove` / `touchEnd`) with explicit timing from a small Node script in `$TMPDIR`. Read state with `Runtime.evaluate` (`document.querySelector('video').currentTime`, `.playbackRate`, `.paused`).
- [ ] **Step 4: Checks** (screenshot each with `adb -e exec-out screencap -p`):
  1. Single tap toggles the controls; a single tap does **not** pause.
  2. Double tap right → `currentTime` +10 (±1) and the ripple shows; three more quick taps → +40 total; double tap left → −10.
  3. Hold 1 s → `playbackRate === 2` and the "2× ▶▶" pill; release → previous rate. Set 1.5× from the speed menu first, hold, release → `1.5`. Pause, hold → plays; release → paused again.
  4. Swipe up on the right → `adb -e shell cmd media_session volume --stream 3 --get` rises; meter shows. Swipe down → falls.
  5. Swipe up on the left → `adb -e shell dumpsys window | grep -i screenBrightness` shows an override; meter shows.
  6. Tap Back to leave the player → brightness override gone (same `dumpsys` line back to default). Re-enter, change brightness, press Home, return → still overridden while in the player.
  7. Drag the scrubber → thick bar, handle and time bubble while dragging; the video seeks once on release.
  8. Previous/next buttons move between episodes (title changes, new episode plays); greyed at the first and last episode; absent on a movie.
  9. A swipe that starts within 24 px of the left edge triggers Android's back gesture, not brightness.
  10. Old-APK behaviour: in the Claude browser pane (no Capacitor), touch-emulated vertical swipes do nothing and nothing errors in the console.
- [ ] **Step 5: Suites.** `pnpm --filter @ott/shared build && pnpm test && pnpm typecheck && git status --porcelain apps/mobile` → green, empty status.
- [ ] **Step 6: Tear down** (uninstall the app, `adb -e reverse --remove-all`, `adb -e emu kill`, stop API/web/proxy, `gradlew --stop`, delete `apps/web/.next-check`) and **report** to the user with screenshots: what passed, anything fixed, and that customers need **a new APK** for the volume/brightness swipes (everything else arrives with the next box redeploy).
