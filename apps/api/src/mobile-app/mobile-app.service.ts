import { Injectable, InternalServerErrorException, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { readFile } from 'node:fs/promises';
import { join, resolve } from 'node:path';
import { z } from 'zod';
import type { AndroidAppInfo } from '@ott/shared';
import type { Env } from '../config/env';

/** The file name is joined onto a URL and a folder, so it may never carry a path. */
const APK_FILE = /^[A-Za-z0-9_.-]+\.apk$/;

const manifestSchema = z.object({
  appId: z.string().min(1),
  appName: z.string().min(1),
  versionCode: z.number().int().positive(),
  versionName: z.string().min(1),
  file: z.string().regex(APK_FILE),
  sizeBytes: z.number().int().nonnegative(),
  sha256: z.string().min(1),
  builtAt: z.string().min(1),
});

/**
 * Reports the newest Android app published to this box. `scripts/build-android.sh` (or Jarvis)
 * drops `latest.json` and the APK into `<LOCAL_UPLOAD_DIR>/apps/android/`, which the box already
 * serves under `/uploads/`.
 */
@Injectable()
export class MobileAppService {
  private readonly logger = new Logger(MobileAppService.name);

  constructor(private readonly config: ConfigService<Env, true>) {}

  async latestAndroid(): Promise<AndroidAppInfo | null> {
    const manifestPath = join(
      resolve(this.config.get('LOCAL_UPLOAD_DIR', { infer: true })),
      'apps',
      'android',
      'latest.json',
    );

    let raw: string;
    try {
      raw = await readFile(manifestPath, 'utf8');
    } catch (e) {
      if ((e as NodeJS.ErrnoException).code === 'ENOENT') return null;
      this.logger.error(`Cannot read ${manifestPath}: ${(e as Error).message}`);
      throw new InternalServerErrorException('The published Android app could not be read');
    }

    const parsed = manifestSchema.safeParse(this.parseJson(raw, manifestPath));
    if (!parsed.success) {
      this.logger.error(`${manifestPath} is not a valid manifest: ${parsed.error.message}`);
      throw new InternalServerErrorException('The published Android app manifest is invalid');
    }

    const base = this.config.get('PUBLIC_ASSET_BASE_URL', { infer: true }).replace(/\/+$/, '');
    return { ...parsed.data, downloadUrl: `${base}/apps/android/${parsed.data.file}` };
  }

  private parseJson(raw: string, manifestPath: string): unknown {
    try {
      return JSON.parse(raw);
    } catch {
      this.logger.error(`${manifestPath} is not valid JSON`);
      throw new InternalServerErrorException('The published Android app manifest is invalid');
    }
  }
}
