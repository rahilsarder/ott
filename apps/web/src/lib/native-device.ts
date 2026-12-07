// Thin wrapper over the Capacitor bridge the Android app injects into the page (`window.Capacitor`).
// The web app does not depend on @capacitor/*: in a browser, or in an APK built before the
// DeviceControls plugin existed, getNativeDeviceControls() is simply null and the swipes stay off.

const PLUGIN = 'DeviceControls';

export interface CapacitorLike {
  isPluginAvailable?(name: string): boolean;
  nativePromise?(plugin: string, method: string, options?: Record<string, unknown>): Promise<unknown>;
}

export interface DeviceState {
  /** 0..1 of the phone's media volume. */
  volume: number;
  /** 0..1 of the window (or system) brightness. */
  brightness: number;
  /** False on devices with fixed volume (e.g. some TVs/Chromebooks). */
  volumeControllable: boolean;
}

export interface NativeDeviceControls {
  getState(): Promise<DeviceState>;
  setVolume(value: number): Promise<void>;
  setBrightness(value: number): Promise<void>;
  resetBrightness(): Promise<void>;
}

const FALLBACK_STATE: DeviceState = { volume: 1, brightness: 0.5, volumeControllable: false };

const clamp01 = (v: number) => (Number.isFinite(v) ? Math.min(1, Math.max(0, v)) : 0);

export function getNativeDeviceControls(
  host: { Capacitor?: CapacitorLike } = globalThis as { Capacitor?: CapacitorLike },
): NativeDeviceControls | null {
  const cap = host.Capacitor;
  if (!cap?.nativePromise || !cap.isPluginAvailable?.(PLUGIN)) return null;
  const call = cap.nativePromise.bind(cap);

  // A failed native call must never break playback.
  const quiet = async (method: string, options?: Record<string, unknown>): Promise<void> => {
    try {
      await call(PLUGIN, method, options);
    } catch {
      /* ignore */
    }
  };

  return {
    async getState() {
      try {
        return (await call(PLUGIN, 'getState')) as DeviceState;
      } catch {
        return { ...FALLBACK_STATE };
      }
    },
    setVolume: (value) => quiet('setVolume', { value: clamp01(value) }),
    setBrightness: (value) => quiet('setBrightness', { value: clamp01(value) }),
    resetBrightness: () => quiet('resetBrightness'),
  };
}

/**
 * While a swipe produces dozens of values a second, keep one native call in flight and send only
 * the newest value when it returns, so calls never queue up behind a slow one.
 */
export function createLatestValueSender(send: (value: number) => Promise<unknown>): (value: number) => void {
  let inFlight = false;
  let queued: { value: number } | null = null;

  const run = (value: number) => {
    inFlight = true;
    send(value)
      .catch(() => undefined)
      .finally(() => {
        inFlight = false;
        if (queued) {
          const next = queued.value;
          queued = null;
          run(next);
        }
      });
  };

  return (value) => {
    if (inFlight) queued = { value };
    else run(value);
  };
}
