import { describe, expect, it, vi } from 'vitest';
import { createLatestValueSender, getNativeDeviceControls } from './native-device';

function host(overrides: { available?: boolean; result?: unknown } = {}) {
  const nativePromise = vi.fn().mockResolvedValue(overrides.result ?? {});
  return {
    nativePromise,
    host: { Capacitor: { isPluginAvailable: () => overrides.available ?? true, nativePromise } },
  };
}

describe('getNativeDeviceControls', () => {
  it('is null without Capacitor', () => {
    expect(getNativeDeviceControls({})).toBeNull();
  });

  it('is null when the plugin is unavailable', () => {
    const { host: h, nativePromise } = host({ available: false });
    expect(getNativeDeviceControls(h)).toBeNull();
    expect(nativePromise).not.toHaveBeenCalled();
  });

  it('setVolume calls the DeviceControls plugin', async () => {
    const { host: h, nativePromise } = host();
    await getNativeDeviceControls(h)!.setVolume(0.5);
    expect(nativePromise).toHaveBeenCalledWith('DeviceControls', 'setVolume', { value: 0.5 });
  });

  it('clamps values to 0..1', async () => {
    const { host: h, nativePromise } = host();
    const c = getNativeDeviceControls(h)!;
    await c.setBrightness(1.4);
    await c.setVolume(-0.2);
    expect(nativePromise).toHaveBeenNthCalledWith(1, 'DeviceControls', 'setBrightness', { value: 1 });
    expect(nativePromise).toHaveBeenNthCalledWith(2, 'DeviceControls', 'setVolume', { value: 0 });
  });

  it('getState passes the plugin result through', async () => {
    const state = { volume: 0.3, brightness: 0.7, volumeControllable: true };
    const { host: h } = host({ result: state });
    expect(await getNativeDeviceControls(h)!.getState()).toEqual(state);
  });

  it('getState falls back when the plugin rejects', async () => {
    const nativePromise = vi.fn().mockRejectedValue(new Error('boom'));
    const c = getNativeDeviceControls({ Capacitor: { isPluginAvailable: () => true, nativePromise } })!;
    expect(await c.getState()).toEqual({ volume: 1, brightness: 0.5, volumeControllable: false });
  });

  it('setters swallow a rejected native call', async () => {
    const nativePromise = vi.fn().mockRejectedValue(new Error('boom'));
    const c = getNativeDeviceControls({ Capacitor: { isPluginAvailable: () => true, nativePromise } })!;
    await expect(c.setVolume(0.5)).resolves.toBeUndefined();
    await expect(c.resetBrightness()).resolves.toBeUndefined();
  });
});

describe('createLatestValueSender', () => {
  it('latest value wins while a call is in flight', async () => {
    const resolvers: Array<() => void> = [];
    const send = vi.fn().mockImplementation(() => new Promise<void>((res) => resolvers.push(res)));
    const push = createLatestValueSender(send);
    push(0.1);
    push(0.2);
    push(0.3);
    expect(send).toHaveBeenCalledTimes(1);
    resolvers[0]();
    await new Promise((r) => setTimeout(r, 0));
    expect(send.mock.calls.map((c) => c[0])).toEqual([0.1, 0.3]);
  });
});
