import type { CapacitorConfig } from '@capacitor/cli';

const appId = process.env.APP_ID ?? 'live.ihub.revera';
const appName = process.env.APP_NAME ?? 'Revera';
const serverUrl = process.env.SERVER_URL ?? 'http://revera.ihub.live';

const config: CapacitorConfig = {
  appId,
  appName,
  webDir: 'www',
  backgroundColor: '#050505',
  appendUserAgent: `OttAndroidApp/${process.env.VERSION_NAME ?? 'dev'}`,
  // Light icons on the status and navigation bars, whatever theme the phone is in: the app is dark.
  plugins: { SystemBars: { style: 'DARK' } },
  server: {
    url: serverUrl,
    cleartext: true,
    errorPath: 'error.html',
  },
  android: {
    webContentsDebuggingEnabled: process.env.DEBUG_WEBVIEW === '1',
  },
};

export default config;
