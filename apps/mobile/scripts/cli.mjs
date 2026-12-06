#!/usr/bin/env node
// Build-script CLI: thin I/O wrappers around the tested helpers in lib.mjs.
// Reads configuration from process.env and never prints a value it was given, so the keystore
// password cannot reach a log through an error message.
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  apkFileName,
  buildManifest,
  lettermarkChar,
  lettermarkSvg,
  renderErrorPage,
  validateBuildEnv,
} from './lib.mjs';

const pkgRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const PNG_MAGIC = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const ICON_SIZE = 1024;
const MIN_ICON_SOURCE = 512;

class CliError extends Error {}
const fail = (message) => {
  throw new CliError(message);
};

function validate() {
  const { ok, errors } = validateBuildEnv(process.env, fs.existsSync);
  if (!ok) fail(errors.join('\n'));
}

async function icon(outDir) {
  if (!outDir) fail('usage: cli.mjs icon <outDir>');
  const { default: sharp } = await import('sharp');
  fs.mkdirSync(outDir, { recursive: true });
  const target = path.join(outDir, 'icon-only.png');
  const iconPath = process.env.ICON_PATH;

  if (iconPath) {
    if (!fs.existsSync(iconPath)) fail('ICON_PATH does not point at an existing file');
    const bytes = fs.readFileSync(iconPath);
    if (bytes.length < PNG_MAGIC.length || !bytes.subarray(0, PNG_MAGIC.length).equals(PNG_MAGIC)) {
      fail('ICON_PATH must be a PNG file');
    }
    const { width = 0, height = 0 } = await sharp(bytes).metadata();
    if (width < MIN_ICON_SOURCE || height < MIN_ICON_SOURCE) {
      fail(`ICON_PATH must be at least ${MIN_ICON_SOURCE}x${MIN_ICON_SOURCE} pixels`);
    }
    await sharp(bytes).resize(ICON_SIZE, ICON_SIZE, { fit: 'cover' }).png().toFile(target);
    return;
  }

  const char = lettermarkChar(process.env.APP_NAME ?? '', process.env.APP_ID ?? '');
  await sharp(Buffer.from(lettermarkSvg(char, ICON_SIZE))).png().toFile(target);
}

function errorPage() {
  const template = fs.readFileSync(path.join(pkgRoot, 'www', 'error.template.html'), 'utf8');
  const html = renderErrorPage(template, {
    appName: process.env.APP_NAME ?? '',
    serverUrl: process.env.SERVER_URL ?? '',
  });
  fs.writeFileSync(path.join(pkgRoot, 'www', 'error.html'), html);
}

function manifest(apkPath) {
  if (!apkPath || !fs.existsSync(apkPath)) fail('manifest needs the path of an existing APK');
  const outDir = process.env.OUT_DIR;
  if (!outDir) fail('OUT_DIR is required');
  const bytes = fs.readFileSync(apkPath);
  const m = buildManifest({
    appId: process.env.APP_ID,
    appName: process.env.APP_NAME,
    versionCode: process.env.VERSION_CODE,
    versionName: process.env.VERSION_NAME,
    file: path.basename(apkPath),
    sizeBytes: bytes.length,
    sha256: crypto.createHash('sha256').update(bytes).digest('hex'),
    builtAt: new Date().toISOString(),
  });
  if (m.file !== apkFileName(m.appId, m.versionName)) {
    fail('APK file name does not match APP_ID and VERSION_NAME');
  }
  fs.mkdirSync(outDir, { recursive: true });
  fs.writeFileSync(path.join(outDir, 'latest.json'), `${JSON.stringify(m, null, 2)}\n`);
}

function checkConfig(configPath) {
  if (!configPath || !fs.existsSync(configPath)) fail('check-config needs the path of a capacitor config JSON');
  const config = JSON.parse(fs.readFileSync(configPath, 'utf8'));
  if (config?.server?.url !== process.env.SERVER_URL) {
    fail('the generated Capacitor config does not carry SERVER_URL; the app would load the wrong site');
  }
}

const COMMANDS = { validate, icon, 'error-page': errorPage, manifest, 'check-config': checkConfig };

const [command, ...args] = process.argv.slice(2);
try {
  const run = COMMANDS[command];
  if (!run) fail(`unknown command${command ? '' : ' (none given)'}; expected one of: ${Object.keys(COMMANDS).join(', ')}`);
  await run(...args);
} catch (e) {
  console.error(e instanceof CliError ? e.message : `cli.mjs ${command}: ${e.message}`);
  process.exit(1);
}
