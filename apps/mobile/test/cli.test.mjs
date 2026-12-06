import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import sharp from 'sharp';

const pkgRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const cli = path.join(pkgRoot, 'scripts', 'cli.mjs');

let tmp;
let keystore;
before(() => {
  tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'mobile-cli-'));
  keystore = path.join(tmp, 'k.p12');
  fs.writeFileSync(keystore, 'not-a-real-keystore');
});
after(() => fs.rmSync(tmp, { recursive: true, force: true }));

function baseEnv(extra = {}) {
  return {
    PATH: process.env.PATH,
    APP_ID: 'live.ihub.revera',
    APP_NAME: 'Revera',
    SERVER_URL: 'http://revera.ihub.live',
    VERSION_CODE: '3',
    VERSION_NAME: '1.0.3',
    KEYSTORE_PATH: keystore,
    KEYSTORE_PASSWORD: 'super-secret-pw',
    KEY_ALIAS: 'revera',
    OUT_DIR: path.join(tmp, 'out'),
    ...extra,
  };
}

function run(args, env) {
  return spawnSync(process.execPath, [cli, ...args], { env, cwd: tmp, encoding: 'utf8' });
}

test('validate exits 0 for a complete env', () => {
  const r = run(['validate'], baseEnv());
  assert.equal(r.status, 0, r.stderr);
});

test('validate exits 1 and names the missing variable', () => {
  const env = baseEnv();
  delete env.APP_ID;
  const r = run(['validate'], env);
  assert.equal(r.status, 1);
  assert.match(r.stderr, /APP_ID/);
});

test('validate never prints the keystore password', () => {
  const r = run(['validate'], baseEnv({ APP_ID: 'bad' }));
  assert.equal(r.status, 1);
  assert.ok(!r.stdout.includes('super-secret-pw') && !r.stderr.includes('super-secret-pw'));
});

test('an unknown command exits 1', () => assert.equal(run(['nope'], baseEnv()).status, 1));

test('icon without ICON_PATH writes a 1024x1024 lettermark PNG', async () => {
  const outDir = path.join(tmp, 'icon-default');
  const r = run(['icon', outDir], baseEnv());
  assert.equal(r.status, 0, r.stderr);
  const meta = await sharp(path.join(outDir, 'icon-only.png')).metadata();
  assert.equal(meta.format, 'png');
  assert.equal(meta.width, 1024);
  assert.equal(meta.height, 1024);
});

test('icon resizes a supplied PNG to 1024x1024', async () => {
  const src = path.join(tmp, 'logo.png');
  await sharp({ create: { width: 800, height: 600, channels: 3, background: '#123456' } }).png().toFile(src);
  const outDir = path.join(tmp, 'icon-custom');
  const r = run(['icon', outDir], baseEnv({ ICON_PATH: src }));
  assert.equal(r.status, 0, r.stderr);
  const meta = await sharp(path.join(outDir, 'icon-only.png')).metadata();
  assert.equal(meta.width, 1024);
  assert.equal(meta.height, 1024);
});

test('icon rejects a source under 512px', async () => {
  const src = path.join(tmp, 'small.png');
  await sharp({ create: { width: 300, height: 300, channels: 3, background: '#fff' } }).png().toFile(src);
  const r = run(['icon', path.join(tmp, 'icon-small')], baseEnv({ ICON_PATH: src }));
  assert.equal(r.status, 1);
  assert.match(r.stderr, /ICON_PATH/);
});

test('icon rejects a non-PNG source', async () => {
  const src = path.join(tmp, 'logo.jpg');
  await sharp({ create: { width: 800, height: 800, channels: 3, background: '#fff' } }).jpeg().toFile(src);
  const r = run(['icon', path.join(tmp, 'icon-jpg')], baseEnv({ ICON_PATH: src }));
  assert.equal(r.status, 1);
  assert.match(r.stderr, /PNG/);
});

test('manifest writes latest.json with the real sha256 and the file basename', () => {
  const apk = path.join(tmp, 'live.ihub.revera-1.0.3.apk');
  fs.writeFileSync(apk, Buffer.from('fake apk bytes'));
  const r = run(['manifest', apk], baseEnv());
  assert.equal(r.status, 0, r.stderr);
  const m = JSON.parse(fs.readFileSync(path.join(tmp, 'out', 'latest.json'), 'utf8'));
  assert.equal(m.sha256, crypto.createHash('sha256').update(fs.readFileSync(apk)).digest('hex'));
  assert.equal(m.file, 'live.ihub.revera-1.0.3.apk');
  assert.equal(m.sizeBytes, 14);
  assert.equal(m.versionCode, 3);
  assert.equal(m.appId, 'live.ihub.revera');
  assert.ok(!Number.isNaN(Date.parse(m.builtAt)));
  assert.ok(!JSON.stringify(m).includes('super-secret-pw'));
});

test('manifest exits 1 when the APK does not exist', () =>
  assert.equal(run(['manifest', path.join(tmp, 'missing.apk')], baseEnv()).status, 1));

test('check-config exits 1 when server.url differs', () => {
  const cfg = path.join(tmp, 'other.json');
  fs.writeFileSync(cfg, JSON.stringify({ server: { url: 'http://other.host' } }));
  assert.equal(run(['check-config', cfg], baseEnv()).status, 1);
});

test('check-config exits 0 when server.url matches exactly', () => {
  const cfg = path.join(tmp, 'match.json');
  fs.writeFileSync(cfg, JSON.stringify({ server: { url: 'http://revera.ihub.live' } }));
  assert.equal(run(['check-config', cfg], baseEnv()).status, 0);
});

test('error-page renders the template with the app name and server URL', () => {
  const out = path.join(pkgRoot, 'www', 'error.html');
  try {
    const r = run(['error-page'], baseEnv({ APP_NAME: `Rahil's <TV>` }));
    assert.equal(r.status, 0, r.stderr);
    const html = fs.readFileSync(out, 'utf8');
    assert.ok(html.includes('Rahil&#39;s &lt;TV&gt;'));
    assert.ok(html.includes('"http://revera.ihub.live"'));
    assert.ok(!html.includes('__APP_NAME__') && !html.includes('__SERVER_URL__'));
    assert.match(html, /Retry/);
  } finally {
    fs.rmSync(out, { force: true });
  }
});
