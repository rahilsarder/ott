/** What `GET /api/mobile-app/android` reports: the newest published Android app plus where to download it. */
export interface AndroidAppInfo {
  appId: string;
  appName: string;
  versionCode: number;
  versionName: string;
  file: string;
  sizeBytes: number;
  sha256: string;
  builtAt: string;
  downloadUrl: string;
}
