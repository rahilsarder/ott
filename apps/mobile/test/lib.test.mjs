import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  validateBuildEnv,
  androidStringEscape,
  lettermarkChar,
  lettermarkSvg,
  apkFileName,
  buildManifest,
  renderErrorPage,
} from '../scripts/lib.mjs';

const good = {
  APP_ID: 'live.ihub.revera',
  APP_NAME: 'Revera',
  SERVER_URL: 'http://revera.ihub.live',
  VERSION_CODE: '3',
  VERSION_NAME: '1.0.3',
  KEYSTORE_PATH: '/k.p12',
  KEYSTORE_PASSWORD: 's3cret-pass',
  KEY_ALIAS: 'revera',
  OUT_DIR: '/out',
};
const exists = () => true;

test('validateBuildEnv accepts a complete env', () =>
  assert.deepEqual(validateBuildEnv(good, exists), { ok: true, errors: [] }));

test('validateBuildEnv names each missing variable', () => {
  const { ok, errors } = validateBuildEnv({ ...good, APP_ID: undefined, OUT_DIR: '' }, exists);
  assert.equal(ok, false);
  assert.ok(errors.some((e) => e.includes('APP_ID')));
  assert.ok(errors.some((e) => e.includes('OUT_DIR')));
});

for (const bad of ['Live.ihub.x', 'revera', 'live.1hub.x', 'live..x', 'live.ihub-x.y']) {
  test(`validateBuildEnv rejects APP_ID ${bad}`, () =>
    assert.equal(validateBuildEnv({ ...good, APP_ID: bad }, exists).ok, false));
}

for (const bad of ['revera.ihub.live', 'http://revera.ihub.live/', 'http://revera.ihub.live/app', 'ftp://x.y']) {
  test(`validateBuildEnv rejects SERVER_URL ${bad}`, () =>
    assert.equal(validateBuildEnv({ ...good, SERVER_URL: bad }, exists).ok, false));
}

test('validateBuildEnv accepts a port', () =>
  assert.equal(validateBuildEnv({ ...good, SERVER_URL: 'http://10.0.0.5:8080' }, exists).ok, true));

for (const bad of ['0', '-1', '1.5', 'x', '2100000001']) {
  test(`validateBuildEnv rejects VERSION_CODE ${bad}`, () =>
    assert.equal(validateBuildEnv({ ...good, VERSION_CODE: bad }, exists).ok, false));
}

test('validateBuildEnv rejects VERSION_NAME 1', () =>
  assert.equal(validateBuildEnv({ ...good, VERSION_NAME: '1' }, exists).ok, false));

test('validateBuildEnv rejects a missing keystore file', () =>
  assert.equal(validateBuildEnv(good, () => false).ok, false));

test('validateBuildEnv rejects an APP_NAME over 30 chars', () =>
  assert.equal(validateBuildEnv({ ...good, APP_NAME: 'x'.repeat(31) }, exists).ok, false));

test('validateBuildEnv never echoes the keystore password', () => {
  const { errors } = validateBuildEnv({ ...good, KEYSTORE_PASSWORD: 'abc', KEY_ALIAS: '' }, exists);
  assert.ok(errors.length > 0);
  assert.ok(errors.every((e) => !e.includes('abc')));
});

test('validateBuildEnv rejects a keystore password under 6 chars', () =>
  assert.equal(validateBuildEnv({ ...good, KEYSTORE_PASSWORD: 'abc' }, exists).ok, false));

test('androidStringEscape escapes resource metacharacters', () => {
  assert.equal(androidStringEscape(`Rahil's "TV" & more`), `Rahil\\'s \\"TV\\" & more`);
  assert.equal(androidStringEscape('a\\b'), 'a\\\\b');
  assert.equal(androidStringEscape('@home'), '\\@home');
  assert.equal(androidStringEscape('?x'), '\\?x');
});

test('androidStringEscape leaves & and < for Gradle, which XML-escapes resValue text itself', () =>
  assert.equal(androidStringEscape('A & B <i>'), 'A & B <i>'));

test('lettermarkChar takes the first letter or digit, uppercased', () => {
  assert.equal(lettermarkChar('revera', 'live.ihub.revera'), 'R');
  assert.equal(lettermarkChar('  9xm', 'live.ihub.x'), '9');
  assert.equal(lettermarkChar('"Ins" TV', 'live.ihub.ins'), 'I');
});

test('lettermarkChar falls back to the app id when the name has no Latin letter or digit', () =>
  assert.equal(lettermarkChar('রেভেরা', 'live.ihub.revera'), 'R'));

test('lettermarkSvg is a square SVG with the brand colours and the letter', () => {
  const svg = lettermarkSvg('R');
  assert.match(svg, /width="1024"/);
  assert.match(svg, /#e50914/i);
  assert.match(svg, />R</);
});

test('apkFileName joins app id and version', () =>
  assert.equal(apkFileName('live.ihub.revera', '1.0.3'), 'live.ihub.revera-1.0.3.apk'));

test('buildManifest coerces numbers and keeps exact keys', () => {
  const m = buildManifest({
    appId: 'a.b',
    appName: 'B',
    versionCode: '3',
    versionName: '1.0.3',
    file: 'a.b-1.0.3.apk',
    sizeBytes: '10',
    sha256: 'ff',
    builtAt: '2026-11-30T00:00:00.000Z',
  });
  assert.deepEqual(Object.keys(m), [
    'appId',
    'appName',
    'versionCode',
    'versionName',
    'file',
    'sizeBytes',
    'sha256',
    'builtAt',
  ]);
  assert.equal(m.versionCode, 3);
  assert.equal(m.sizeBytes, 10);
});

test('renderErrorPage escapes the name for HTML and the URL for JavaScript', () => {
  const html = renderErrorPage('<h1>__APP_NAME__</h1><script>go(__SERVER_URL__)</script>', {
    appName: `<Rahil's>`,
    serverUrl: 'http://x.y',
  });
  assert.ok(html.includes('&lt;Rahil&#39;s&gt;'));
  assert.ok(html.includes('go("http://x.y")'));
});

test('renderErrorPage inserts a name containing $ patterns literally', () => {
  const html = renderErrorPage('<h1>__APP_NAME__</h1>', { appName: 'Cash$$ A$&B', serverUrl: 'http://x.y' });
  assert.equal(html, '<h1>Cash$$ A$&amp;B</h1>');
});
