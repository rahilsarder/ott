// Pure helpers for the per-customer Android build. No file or network access except where a
// caller passes it in, so everything here is unit-tested without a Gradle build.

const REQUIRED = [
  'APP_ID',
  'APP_NAME',
  'SERVER_URL',
  'VERSION_CODE',
  'VERSION_NAME',
  'KEYSTORE_PATH',
  'KEYSTORE_PASSWORD',
  'KEY_ALIAS',
  'OUT_DIR',
];

const APP_ID_RE = /^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$/;
const SERVER_URL_RE = /^https?:\/\/[^/\s:]+(:\d{1,5})?$/;
const VERSION_NAME_RE = /^\d+(\.\d+){1,3}$/;
const KEY_ALIAS_RE = /^[A-Za-z0-9_.-]+$/;
const MAX_VERSION_CODE = 2_100_000_000;

/**
 * Checks the build-script contract. Error messages name the variable but never echo a value, so
 * a keystore password can't leak into a log through a validation failure.
 */
export function validateBuildEnv(env, fileExists) {
  const errors = [];

  for (const name of REQUIRED) {
    const value = env[name];
    if (value === undefined || String(value).trim() === '') errors.push(`${name} is required`);
  }
  if (errors.length > 0) return { ok: false, errors };

  if (!APP_ID_RE.test(env.APP_ID)) {
    errors.push('APP_ID must be a valid Android application id (lowercase, dot-separated, e.g. live.ihub.revera)');
  }
  const name = env.APP_NAME.trim();
  if (name.length < 1 || name.length > 30) errors.push('APP_NAME must be 1-30 characters');
  if (!SERVER_URL_RE.test(env.SERVER_URL)) {
    errors.push('SERVER_URL must look like http(s)://host[:port] with no path or trailing slash');
  }
  const code = Number(env.VERSION_CODE);
  if (!/^\d+$/.test(env.VERSION_CODE) || code < 1 || code > MAX_VERSION_CODE) {
    errors.push(`VERSION_CODE must be a whole number from 1 to ${MAX_VERSION_CODE}`);
  }
  if (!VERSION_NAME_RE.test(env.VERSION_NAME)) errors.push('VERSION_NAME must look like 1.0.3');
  if (!KEY_ALIAS_RE.test(env.KEY_ALIAS)) errors.push('KEY_ALIAS may only contain letters, digits, _ . -');
  if (env.KEYSTORE_PASSWORD.length < 6) errors.push('KEYSTORE_PASSWORD must be at least 6 characters');
  if (!fileExists(env.KEYSTORE_PATH)) errors.push('KEYSTORE_PATH does not point at an existing file');

  return { ok: errors.length === 0, errors };
}

/**
 * Escapes a string for an Android string resource passed through Gradle (`resValue`), where an
 * unescaped apostrophe or quote breaks resource compilation. `&` and `<` are deliberately left
 * alone: AGP XML-escapes the value itself, so escaping them here would show a literal `&amp;`.
 */
export function androidStringEscape(s) {
  const body = s
    .replace(/\\/g, '\\\\')
    .replace(/'/g, "\\'")
    .replace(/"/g, '\\"');
  return /^[@?]/.test(body) ? `\\${body}` : body;
}

/** The single character shown on a generated icon: first Latin letter/digit of the name, else of the app id's last label. */
export function lettermarkChar(appName, appId) {
  const fromName = appName.match(/[A-Za-z0-9]/);
  if (fromName) return fromName[0].toUpperCase();
  const lastLabel = appId.split('.').pop() ?? '';
  const fromId = lastLabel.match(/[A-Za-z0-9]/);
  return (fromId ? fromId[0] : 'A').toUpperCase();
}

/** Square lettermark: white letter on the web app's accent red. */
export function lettermarkSvg(char, size = 1024) {
  const fontSize = Math.round(size * 0.58);
  return (
    `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">` +
    `<rect width="${size}" height="${size}" fill="#e50914"/>` +
    `<text x="50%" y="50%" text-anchor="middle" dominant-baseline="central" ` +
    `font-family="Helvetica, Arial, sans-serif" font-weight="700" font-size="${fontSize}" fill="#ffffff">${char}</text>` +
    `</svg>`
  );
}

export function apkFileName(appId, versionName) {
  return `${appId}-${versionName}.apk`;
}

/** The `latest.json` the box's API reports; the key order is part of the contract. */
export function buildManifest({ appId, appName, versionCode, versionName, file, sizeBytes, sha256, builtAt }) {
  return {
    appId,
    appName,
    versionCode: Number(versionCode),
    versionName,
    file,
    sizeBytes: Number(sizeBytes),
    sha256,
    builtAt,
  };
}

const HTML_ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

/** Fills the error page template: the name is HTML-escaped, the URL is emitted as a JS string literal. */
export function renderErrorPage(template, { appName, serverUrl }) {
  const safeName = appName.replace(/[&<>"']/g, (c) => HTML_ESCAPES[c]);
  const safeUrl = JSON.stringify(serverUrl);
  // Replacer functions, not strings: a string replacement would expand `$&` / `$$` inside a brand name.
  return template.replaceAll('__APP_NAME__', () => safeName).replaceAll('__SERVER_URL__', () => safeUrl);
}
