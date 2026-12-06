import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { MobileAppService } from '../src/mobile-app/mobile-app.service';

const manifest = {
  appId: 'live.ihub.revera',
  appName: 'Revera',
  versionCode: 3,
  versionName: '1.0.3',
  file: 'live.ihub.revera-1.0.3.apk',
  sizeBytes: 3004993,
  sha256: 'ab'.repeat(32),
  builtAt: '2026-12-06T14:16:31.778Z',
};

describe('MobileAppService.latestAndroid', () => {
  let dir: string;

  const makeService = () => {
    const values: Record<string, string> = {
      LOCAL_UPLOAD_DIR: dir,
      PUBLIC_ASSET_BASE_URL: 'http://box/uploads/',
    };
    return new MobileAppService({ get: (key: string) => values[key] } as never);
  };

  const publish = async (contents: unknown) => {
    const androidDir = join(dir, 'apps', 'android');
    await mkdir(androidDir, { recursive: true });
    await writeFile(
      join(androidDir, 'latest.json'),
      typeof contents === 'string' ? contents : JSON.stringify(contents),
    );
  };

  beforeEach(async () => {
    dir = await mkdtemp(join(tmpdir(), 'mobile-app-'));
  });
  afterEach(() => rm(dir, { recursive: true, force: true }));

  it('resolves null when nothing has been published', async () => {
    await expect(makeService().latestAndroid()).resolves.toBeNull();
  });

  it('returns the manifest plus a download URL, collapsing the base URL trailing slash', async () => {
    await publish(manifest);
    await expect(makeService().latestAndroid()).resolves.toEqual({
      ...manifest,
      downloadUrl: 'http://box/uploads/apps/android/live.ihub.revera-1.0.3.apk',
    });
  });

  it('rejects invalid JSON', async () => {
    await publish('{ not json');
    await expect(makeService().latestAndroid()).rejects.toThrow();
  });

  it.each(['../secret.apk', 'x.txt', 'sub/dir.apk', '/etc/passwd.apk'])(
    'rejects a manifest whose file is %s',
    async (file) => {
      await publish({ ...manifest, file });
      await expect(makeService().latestAndroid()).rejects.toThrow();
    },
  );

  it('rejects a manifest with versionCode missing', async () => {
    const { versionCode: _omit, ...rest } = manifest;
    await publish(rest);
    await expect(makeService().latestAndroid()).rejects.toThrow();
  });

  it('rejects a manifest with a non-numeric versionCode', async () => {
    await publish({ ...manifest, versionCode: '3' });
    await expect(makeService().latestAndroid()).rejects.toThrow();
  });

  it('resolves null when the android folder exists but holds no latest.json', async () => {
    await mkdir(join(dir, 'apps', 'android'), { recursive: true });
    await expect(makeService().latestAndroid()).resolves.toBeNull();
  });
});
