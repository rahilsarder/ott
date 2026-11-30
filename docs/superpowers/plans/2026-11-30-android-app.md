# Per-customer Android App (OTT repo) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Capacitor app shell (`apps/mobile`) that loads a customer's own site. One script turns a customer's
address, name and icon into a signed APK. The API reports the latest APK, and a `/app` page on the customer's site
offers it.

**Architecture:** Capacitor 8.6.3 loads `SERVER_URL` in an Android WebView (`server.url`). A custom `MainActivity`
replaces Capacitor's broken full-screen and Back handling. Per-customer values reach the build only through
environment variables and Gradle properties; everything a build generates is git-ignored. Small pure build helpers
live in `scripts/lib.mjs`, tested with `node --test`. The box serves APKs from its existing `/uploads/`, and a new
public API endpoint reports `latest.json`.

**Tech Stack:** Capacitor 8.6.3 (Android: minSdk 24, compile/target SDK 36, AGP 8.13, Gradle 8.14.3, JDK 21),
`@capacitor/assets` 4.0.0, sharp, Node ESM scripts + `node:test`, NestJS + Vitest (API), Next.js 15 + React Query
(web).

**Spec:** `docs/superpowers/specs/2026-11-30-android-app-design.md` — read it first; this plan implements its
"Project A". Plan B (Jarvis) is `/Users/rahil/Programming/jarvis/docs/superpowers/plans/2026-11-30-android-build.md`.

## Global Constraints

- Pin exact versions: `@capacitor/core`, `@capacitor/cli`, `@capacitor/android` = `8.6.3`; `@capacitor/assets` = `4.0.0`. Do **not** add `@capacitor/app`.
- Java package / Gradle `namespace` is fixed: `live.ihub.ottapp`. Default dev values: `APP_ID=live.ihub.revera`, `APP_NAME=Revera`, `SERVER_URL=http://revera.ihub.live`.
- Colours: WebView background and launch background `#050505`; lettermark background `#e50914`, letter white.
- Build-script contract (exact names): required env `APP_ID APP_NAME SERVER_URL VERSION_CODE VERSION_NAME KEYSTORE_PATH KEYSTORE_PASSWORD KEY_ALIAS OUT_DIR`; optional `ICON_PATH`; needs `JAVA_HOME`, `ANDROID_HOME`. Output `$OUT_DIR/<APP_ID>-<VERSION_NAME>.apk` and `$OUT_DIR/latest.json` = `{appId, appName, versionCode, versionName, file, sizeBytes, sha256, builtAt}`.
- Box file layout: `/srv/ott/apps/api/uploads/apps/android/<file>.apk` and `.../latest.json`, i.e. `<LOCAL_UPLOAD_DIR>/apps/android/`.
- API endpoint: `GET /api/mobile-app/android`, public, `Cache-Control: no-store`; 404 when there's no `latest.json`.
- `KEYSTORE_PASSWORD` must never appear in any output, error message or committed file.
- After any build, `git status --porcelain apps/mobile` must be empty: everything generated is git-ignored.
- Never touch `ops/deploy.sh` or `ops/nginx.conf`. Never commit `apps/tv/.../NetworkConfig.kt`, `.claude/launch.json`, `apps/tv/app/src/debug/`, or `docs/superpowers/plans/2026-09-15-tv-browse.md`.
- Gradle needs JDK 21: prefix with `JAVA_HOME=/opt/homebrew/opt/openjdk@21`. Use `ANDROID_HOME=/Users/rahil/Library/Android/sdk`.
- End every commit with the `Co-Authored-By:` trailer your session's attribution instructions specify. Work directly on `main`.

## Review Focus

1. **A customer name with an apostrophe, quotes or `&`** (e.g. `Rahil's TV`) must build, and show correctly on the launcher and the error page. An unescaped apostrophe breaks Android resource compilation. → Task 2 tests `androidStringEscape` and `renderErrorPage` escaping.
2. **A non-Latin brand name** (e.g. `রেভেরা`): the lettermark falls back to a sensible character rather than an empty or garbled icon. → Task 2 tests `lettermarkChar`.
3. **Installing a new version over an old one keeps the viewer signed in** (same key, higher version code). → Task 8 device check.
4. **Box unreachable on the very first launch** shows the branded error page, not a blank screen, and Retry recovers. → Task 8 device check.
5. **`latest.json` corrupt, or naming a file with a path** (`../x.apk`): the API answers 500 and never serves a path outside the folder. → Task 6 tests.

---

### Task 1: Scaffold `apps/mobile` and the Android project

**Files:**
- Create: `apps/mobile/package.json`, `apps/mobile/capacitor.config.ts`, `apps/mobile/www/index.html`, `apps/mobile/.gitignore`
- Create (generated, then committed): `apps/mobile/android/**` via `npx cap add android`
- Modify: `pnpm-lock.yaml`

**Interfaces:**
- Produces: package `@ott/mobile` with scripts `"test": "node --test test/"`, `"build:android": "bash scripts/build-android.sh"`. `capacitor.config.ts` reads `APP_ID`, `APP_NAME`, `SERVER_URL`, `VERSION_NAME`, `DEBUG_WEBVIEW` from `process.env`, with the dev defaults from Global Constraints.

- [ ] **Step 1: Create the package.** `package.json`: `"name": "@ott/mobile"`, `"private": true`, `"type": "module"`; dependencies pinned as in Global Constraints; devDependencies `@capacitor/assets` `4.0.0` and `sharp` `^0.33.5` (the version `apps/api` already uses).
- [ ] **Step 2: `capacitor.config.ts`** exports a `CapacitorConfig` with:
  - `appId`, `appName`, `webDir: 'www'`, `backgroundColor: '#050505'`
  - `appendUserAgent: \`OttAndroidApp/${VERSION_NAME ?? 'dev'}\``
  - `server: { url: SERVER_URL, cleartext: true, errorPath: 'error.html' }`
  - `android: { webContentsDebuggingEnabled: process.env.DEBUG_WEBVIEW === '1' }`
- [ ] **Step 3: `www/index.html`** is a minimal HTML page with a `#050505` background (Capacitor requires a webDir; it isn't shown while `server.url` is set).
- [ ] **Step 4: Install and create the Android project.**
  Run: `pnpm install` then, in `apps/mobile`, `APP_ID=live.ihub.ottapp APP_NAME=Ott npx cap add android`
  Expected: `android/` exists; `MainActivity.java` is under `android/app/src/main/java/live/ihub/ottapp/`.
- [ ] **Step 5: Remove template icons and splash images, and ignore everything the build regenerates.**
  - Delete all `android/app/src/main/res/mipmap-*` directories, `drawable*/splash.png`, `drawable/ic_launcher_background.xml`, `drawable-v24/ic_launcher_foreground.xml` and `values/ic_launcher_background.xml`.
  - `apps/mobile/.gitignore` ignores: `www/error.html`, `.build-lock/`, `android/app/src/main/res/mipmap-*/`, `android/app/src/main/res/drawable*/splash.png`, `android/app/src/main/res/values/ic_launcher_background.xml`, `android/app/src/main/res/drawable*/ic_launcher_*`, `assets-src/`, `build/`.
  - Keep the template's own `android/.gitignore` entries (generated `assets/public`, `capacitor.config.json`, `capacitor.plugins.json`, `build/`).
- [ ] **Step 6: Verify the sync works and the tree is clean.**
  Run: in `apps/mobile`, `npx cap sync android && git status --porcelain .`
  Expected: sync succeeds; `git status` lists only the new (untracked) files you created in Steps 1–5. Nothing generated by the sync appears.
- [ ] **Step 7: Commit** `apps/mobile` and `pnpm-lock.yaml`: `feat(mobile): scaffold the Capacitor Android shell`.

### Task 2: Pure build helpers (`scripts/lib.mjs`)

**Files:**
- Create: `apps/mobile/scripts/lib.mjs`
- Test: `apps/mobile/test/lib.test.mjs` (`node:test` + `node:assert/strict`)

**Interfaces:**
- Produces (all named exports of `scripts/lib.mjs`):
  - `validateBuildEnv(env: Record<string,string|undefined>, fileExists: (p:string)=>boolean) -> { ok: boolean, errors: string[] }`
  - `androidStringEscape(s: string) -> string`
  - `lettermarkChar(appName: string, appId: string) -> string`
  - `lettermarkSvg(char: string, size?: number = 1024) -> string`
  - `apkFileName(appId: string, versionName: string) -> string`
  - `buildManifest(fields) -> {appId, appName, versionCode:number, versionName, file, sizeBytes:number, sha256, builtAt}`
  - `renderErrorPage(template: string, { appName: string, serverUrl: string }) -> string`

- [ ] **Step 1: Write the failing tests** in `test/lib.test.mjs`:

```js
const good = { APP_ID: 'live.ihub.revera', APP_NAME: 'Revera', SERVER_URL: 'http://revera.ihub.live',
  VERSION_CODE: '3', VERSION_NAME: '1.0.3', KEYSTORE_PATH: '/k.p12', KEYSTORE_PASSWORD: 's3cret-pass',
  KEY_ALIAS: 'revera', OUT_DIR: '/out' };
const exists = () => true;

test('validateBuildEnv accepts a complete env', () => assert.deepEqual(validateBuildEnv(good, exists), { ok: true, errors: [] }));
test('validateBuildEnv names each missing variable', () => {
  const { ok, errors } = validateBuildEnv({ ...good, APP_ID: undefined, OUT_DIR: '' }, exists);
  assert.equal(ok, false);
  assert.ok(errors.some((e) => e.includes('APP_ID')));
  assert.ok(errors.some((e) => e.includes('OUT_DIR')));
});
for (const bad of ['Live.ihub.x', 'revera', 'live.1hub.x', 'live..x', 'live.ihub-x.y'])
  test(`validateBuildEnv rejects APP_ID ${bad}`, () => assert.equal(validateBuildEnv({ ...good, APP_ID: bad }, exists).ok, false));
for (const bad of ['revera.ihub.live', 'http://revera.ihub.live/', 'http://revera.ihub.live/app', 'ftp://x.y'])
  test(`validateBuildEnv rejects SERVER_URL ${bad}`, () => assert.equal(validateBuildEnv({ ...good, SERVER_URL: bad }, exists).ok, false));
test('validateBuildEnv accepts a port', () => assert.equal(validateBuildEnv({ ...good, SERVER_URL: 'http://10.0.0.5:8080' }, exists).ok, true));
for (const bad of ['0', '-1', '1.5', 'x', '2100000001'])
  test(`validateBuildEnv rejects VERSION_CODE ${bad}`, () => assert.equal(validateBuildEnv({ ...good, VERSION_CODE: bad }, exists).ok, false));
test('validateBuildEnv rejects VERSION_NAME 1', () => assert.equal(validateBuildEnv({ ...good, VERSION_NAME: '1' }, exists).ok, false));
test('validateBuildEnv rejects a missing keystore file', () => assert.equal(validateBuildEnv(good, () => false).ok, false));
test('validateBuildEnv rejects an APP_NAME over 30 chars', () => assert.equal(validateBuildEnv({ ...good, APP_NAME: 'x'.repeat(31) }, exists).ok, false));
test('validateBuildEnv never echoes the keystore password', () => {
  const { errors } = validateBuildEnv({ ...good, KEYSTORE_PASSWORD: 'abc', KEY_ALIAS: '' }, exists);
  assert.ok(errors.length > 0);
  assert.ok(errors.every((e) => !e.includes('abc')));
});
test('validateBuildEnv rejects a keystore password under 6 chars', () => assert.equal(validateBuildEnv({ ...good, KEYSTORE_PASSWORD: 'abc' }, exists).ok, false));

test('androidStringEscape escapes resource metacharacters', () => {
  assert.equal(androidStringEscape(`Rahil's "TV" & more`), `Rahil\\'s \\"TV\\" &amp; more`);
  assert.equal(androidStringEscape('@home'), '\\@home');
  assert.equal(androidStringEscape('?x'), '\\?x');
});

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

test('apkFileName joins app id and version', () => assert.equal(apkFileName('live.ihub.revera', '1.0.3'), 'live.ihub.revera-1.0.3.apk'));
test('buildManifest coerces numbers and keeps exact keys', () => {
  const m = buildManifest({ appId: 'a.b', appName: 'B', versionCode: '3', versionName: '1.0.3', file: 'a.b-1.0.3.apk',
    sizeBytes: '10', sha256: 'ff', builtAt: '2026-11-30T00:00:00.000Z' });
  assert.deepEqual(Object.keys(m), ['appId', 'appName', 'versionCode', 'versionName', 'file', 'sizeBytes', 'sha256', 'builtAt']);
  assert.equal(m.versionCode, 3);
  assert.equal(m.sizeBytes, 10);
});

test('renderErrorPage escapes the name for HTML and the URL for JavaScript', () => {
  const html = renderErrorPage('<h1>__APP_NAME__</h1><script>go(__SERVER_URL__)</script>',
    { appName: `<Rahil's>`, serverUrl: 'http://x.y' });
  assert.ok(html.includes('&lt;Rahil&#39;s&gt;'));
  assert.ok(html.includes('go("http://x.y")'));
});
```

- [ ] **Step 2: Run them and watch them fail.** Run: `pnpm --filter @ott/mobile test`. Expected: FAIL (`lib.mjs` missing).
- [ ] **Step 3: Implement `scripts/lib.mjs`.** Exact rules:
  - `APP_ID` matches `^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$`
  - `SERVER_URL` matches `^https?://[^/\s:]+(:\d{1,5})?$`
  - `VERSION_CODE` is an integer 1–2100000000; `VERSION_NAME` matches `^\d+(\.\d+){1,3}$`
  - `APP_NAME` trimmed is 1–30 chars; `KEY_ALIAS` matches `^[A-Za-z0-9_.-]+$`
  - `KEYSTORE_PASSWORD` length ≥ 6; `KEYSTORE_PATH` must exist (via `fileExists`)
  - `androidStringEscape`: escape `\`, `'`, `"` with a backslash; `&` → `&amp;`, `<` → `&lt;`; a leading `@` or `?` gets a backslash
  - `lettermarkChar`: the first `[A-Za-z0-9]` in the name, else the first such character of the last `appId` label, uppercased
  - `renderErrorPage`: replace `__APP_NAME__` (HTML-escaped: `& < > " '`) and `__SERVER_URL__` (`JSON.stringify`)
- [ ] **Step 4: Run them and watch them pass.** Run: `pnpm --filter @ott/mobile test`. Expected: all pass.
- [ ] **Step 5: Commit:** `feat(mobile): add tested build helpers`.

### Task 3: Build CLI and error page

**Files:**
- Create: `apps/mobile/scripts/cli.mjs`, `apps/mobile/www/error.template.html`
- Test: `apps/mobile/test/cli.test.mjs`

**Interfaces:**
- Consumes: everything exported by `scripts/lib.mjs` (Task 2).
- Produces: `node scripts/cli.mjs <command>`, reading values from `process.env`; exit code 0 or 1 with a message on stderr.
  - `validate` → runs `validateBuildEnv` with `fs.existsSync`; prints every error.
  - `icon <outDir>` → writes `<outDir>/icon-only.png` (1024×1024):
    - from `ICON_PATH`, resized to cover. Reject a non-PNG, or a source under 512 px on either side.
    - otherwise the lettermark, rendered from `lettermarkSvg` with sharp.
  - `error-page` → writes `www/error.html` from `www/error.template.html`.
  - `manifest <apkPath>` → writes `$OUT_DIR/latest.json` (sha256 and size computed in Node; `builtAt` = now in ISO).
  - `check-config <capacitorConfigJsonPath>` → exit 1 unless `server.url === SERVER_URL` exactly.

- [ ] **Step 1: Write the failing tests** (spawn the CLI with `child_process.spawnSync`, in a temp dir):
  - `validate` with a complete env (keystore = a temp file) exits 0.
  - `validate` missing `APP_ID` exits 1, and stderr names `APP_ID`.
  - `icon` without `ICON_PATH` writes a 1024×1024 PNG (check with sharp `metadata()`).
  - `icon` with a 300×300 `ICON_PATH` exits 1.
  - `manifest` writes JSON whose `sha256` equals `crypto.createHash('sha256')` of the file and whose `file` is the basename.
  - `check-config` exits 1 for `{"server":{"url":"http://other.host"}}` and 0 for a match.
- [ ] **Step 2:** Run `pnpm --filter @ott/mobile test`. Expected: the new tests FAIL.
- [ ] **Step 3: Implement `cli.mjs`, and write `www/error.template.html`.**
  - Dark page, `#050505` background, white text, inline CSS, no external assets.
  - Shows `__APP_NAME__` as a heading and the text "Can't reach the server. Check your internet connection."
  - A **Retry** button whose click runs `location.href = __SERVER_URL__`.
- [ ] **Step 4:** Run `pnpm --filter @ott/mobile test`. Expected: all pass.
- [ ] **Step 5: Commit:** `feat(mobile): add the build CLI and branded error page`.

### Task 4: Native Android layer

**Files:**
- Modify: `apps/mobile/android/app/build.gradle`, `.../src/main/AndroidManifest.xml`, `.../res/values/strings.xml`, `.../res/values/styles.xml`, `.../java/live/ihub/ottapp/MainActivity.java`
- Create: `.../res/xml/network_security_config.xml`, `.../res/values/brand_colors.xml`, `.../java/live/ihub/ottapp/FullscreenChromeClient.java`

**Interfaces:**
- Produces:
  - Gradle properties `-PappId`, `-PappName` (already escaped), `-PversionCode`, `-PversionName`, defaulting to the dev values with `versionCode 1` and `versionName "1.0.1"`.
  - Release signing reads the **environment variables** `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`; the release build is signed only when `KEYSTORE_PATH` is set.

- [ ] **Step 1: `build.gradle`.**
  - Set `namespace "live.ihub.ottapp"`.
  - In `defaultConfig`: `applicationId`, `versionCode` and `versionName` from the properties above, plus `resValue "string", "app_name", <appName property>`.
  - Add `signingConfigs.release` built from the env vars, used by `buildTypes.release` only when `KEYSTORE_PATH` is set.
  - Leave `minifyEnabled false`.
- [ ] **Step 2: Resources and manifest.**
  - `strings.xml`: remove `app_name` and `title_activity_main`; set `package_name` and `custom_url_scheme` to `live.ihub.ottapp`.
  - Manifest: remove the activity's `android:label`, and add `android:networkSecurityConfig="@xml/network_security_config"` and `android:usesCleartextTraffic="true"` to `<application>`.
  - `network_security_config.xml`: `<base-config cleartextTrafficPermitted="true" />`.
  - `brand_colors.xml`: `<color name="ink">#050505</color>`.
  - `styles.xml`: in `AppTheme.NoActionBarLaunch`, replace `@drawable/splash` with `@color/ink`.
- [ ] **Step 3: `FullscreenChromeClient extends com.getcapacitor.BridgeWebChromeClient`** — constructor `(Bridge bridge, AppCompatActivity activity)`, `boolean isShowingCustomView()`, `void exitFullscreen()`.
  - `onShowCustomView(view, callback)` must **not** call `callback.onCustomViewHidden()` first (that's Capacitor's bug). If a view is already showing, call `callback.onCustomViewHidden()` and return.
  - Otherwise: store the view and callback; add the view to `(FrameLayout) activity.getWindow().getDecorView()` with `MATCH_PARENT`.
  - Hide the system bars via `WindowCompat.getInsetsController(window, decorView)`: `hide(WindowInsetsCompat.Type.systemBars())`, behaviour `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`.
  - Save `activity.getRequestedOrientation()`, then set `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`.
  - `onHideCustomView()` (no-op when nothing is showing): remove the view, show the system bars, restore the saved orientation, call the stored callback's `onCustomViewHidden()`, and clear the fields.
  - `exitFullscreen()` calls `onHideCustomView()`.
- [ ] **Step 4: `MainActivity extends BridgeActivity`.**
  - `onCreate`: call `super.onCreate`, then `bridge.getWebView().setWebChromeClient(chrome = new FullscreenChromeClient(bridge, this))`.
  - Register `getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {…})`:
    1. If `chrome.isShowingCustomView()`, `chrome.exitFullscreen()`.
    2. Else if the WebView `canGoBack()`, `goBack()`.
    3. Else `finish()`.
- [ ] **Step 5: Verify it compiles and assembles.**
  Run: in `apps/mobile`, `npx cap sync android`, then in `apps/mobile/android`:
  `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ANDROID_HOME=/Users/rahil/Library/Android/sdk ./gradlew assembleDebug`
  Expected: `BUILD SUCCESSFUL`. (The launcher icon is missing until Task 5 generates it; if AAPT fails on
  `@mipmap/ic_launcher`, run `node scripts/cli.mjs icon assets-src` and `npx @capacitor/assets generate --android --assetPath assets-src --iconBackgroundColor '#050505' --iconBackgroundColorDark '#050505'` first.)
- [ ] **Step 6: Commit:** `feat(mobile): fix full-screen video and Back, allow plain HTTP, take customer values from Gradle`.

### Task 5: `build-android.sh` and `create-keystore.sh`

**Files:**
- Create: `apps/mobile/scripts/build-android.sh`, `apps/mobile/scripts/create-keystore.sh`

**Interfaces:**
- Consumes: `cli.mjs` commands (Task 3), the Gradle properties and env signing (Task 4).
- Produces:
  - The build-script contract in Global Constraints. Callable from any working directory: the script `cd`s to `apps/mobile`.
  - `create-keystore.sh <path> <alias>`, which reads the password from env `KEYSTORE_PASSWORD`. It runs `keytool -genkeypair -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 36500 -alias <alias> -dname "CN=<alias>"`, passing `-storepass:env KEYSTORE_PASSWORD -keypass:env KEYSTORE_PASSWORD` (never on argv). It refuses to overwrite an existing file.

- [ ] **Step 1: Write `build-android.sh`** (`set -euo pipefail`). Steps, in order:
  1. `node scripts/cli.mjs validate`.
  2. Take the lock: `mkdir .build-lock`. If that fails, print "another build is running" and exit 1. Remove the lock in an `EXIT` trap.
  3. Install dependencies if `node_modules` is missing: `pnpm install --frozen-lockfile --filter @ott/mobile...`.
  4. Generate icons: `node scripts/cli.mjs icon assets-src`, then `npx @capacitor/assets generate --android --assetPath assets-src --iconBackgroundColor '#050505' --iconBackgroundColorDark '#050505'`.
  5. `node scripts/cli.mjs error-page`.
  6. `npx cap sync android`.
  7. Assemble: `./gradlew -p android assembleRelease -PappId=… -PappName="$(node -e "…androidStringEscape…")" -PversionCode=… -PversionName=…`.
  8. Verify the APK:
     - `"$ANDROID_HOME"/build-tools/<newest>/apksigner verify`.
     - `aapt dump badging` contains `name='$APP_ID'` and `versionCode='$VERSION_CODE'`.
     - `unzip -p <apk> assets/capacitor.config.json > tmp` then `node scripts/cli.mjs check-config tmp`.
  9. Copy the APK to `$OUT_DIR/$(apkFileName)` and run `node scripts/cli.mjs manifest <that path>`.

  Print each step name. Never `set -x`, and never echo the password.
- [ ] **Step 2: Write `create-keystore.sh`** per the Interfaces block.
- [ ] **Step 3: End-to-end build with a throwaway key.**
  Run:
  ```bash
  export KEYSTORE_PASSWORD=test-pass-123
  bash apps/mobile/scripts/create-keystore.sh /tmp/revera-test.p12 revera
  APP_ID=live.ihub.revera APP_NAME=Revera SERVER_URL=http://revera.ihub.live VERSION_CODE=1 VERSION_NAME=1.0.1 \
    KEYSTORE_PATH=/tmp/revera-test.p12 KEY_ALIAS=revera OUT_DIR=/tmp/apk-out \
    JAVA_HOME=/opt/homebrew/opt/openjdk@21 ANDROID_HOME=/Users/rahil/Library/Android/sdk \
    bash apps/mobile/scripts/build-android.sh
  ```
  Expected:
  - Exit 0; `/tmp/apk-out/live.ihub.revera-1.0.1.apk` and `/tmp/apk-out/latest.json` exist.
  - The output never contains `test-pass-123`.
  - `git status --porcelain apps/mobile` is empty.
- [ ] **Step 4: Failure checks**, each expected to exit non-zero, leave no lock directory behind, and keep the tree clean:
  - `SERVER_URL=http://revera.ihub.live/` (trailing slash).
  - A missing `OUT_DIR`.
  - `APP_ID=Revera`.
  - Two builds started together: the second prints "another build is running".
- [ ] **Step 5: Commit:** `feat(mobile): add the per-customer APK build and keystore scripts`.

### Task 6: API endpoint `GET /api/mobile-app/android`

**Files:**
- Create: `packages/shared/src/mobile-app.ts` (export it from the shared index like the other modules), `apps/api/src/mobile-app/mobile-app.service.ts`, `apps/api/src/mobile-app/mobile-app.controller.ts`, `apps/api/src/mobile-app/mobile-app.module.ts`
- Modify: `apps/api/src/app.module.ts` (add `MobileAppModule` to `imports`)
- Test: `apps/api/test/mobile-app.service.spec.ts`

**Interfaces:**
- Produces:
  - `interface AndroidAppInfo { appId: string; appName: string; versionCode: number; versionName: string; file: string; sizeBytes: number; sha256: string; builtAt: string; downloadUrl: string }` in `@ott/shared`.
  - `MobileAppService.latestAndroid(): Promise<AndroidAppInfo | null>`.
  - Controller: `@Public() @Controller('mobile-app')`; `@Get('android') @Header('Cache-Control', 'no-store')`. `null` → `NotFoundException('No Android app has been published yet')`.

- [ ] **Step 1: Write the failing tests.** Construct the service with a fake `ConfigService` (`get(key)` returns `LOCAL_UPLOAD_DIR` = a temp dir, `PUBLIC_ASSET_BASE_URL` = `http://box/uploads/`):
  - With no `apps/android/latest.json`: resolves `null`.
  - With a valid manifest: returns its fields plus `downloadUrl === 'http://box/uploads/apps/android/live.ihub.revera-1.0.3.apk'`. This also checks that the trailing slash on the base URL is collapsed.
  - With invalid JSON: rejects.
  - With a manifest whose `file` is `../secret.apk` or `x.txt`: rejects (`file` must match `^[A-Za-z0-9_.-]+\.apk$`).
  - With `versionCode` missing or not a number: rejects.
- [ ] **Step 2:** Run `pnpm --filter @ott/api exec vitest run test/mobile-app.service.spec.ts`. Expected: FAIL.
- [ ] **Step 3: Implement the service, controller and module.** Read with `fs/promises`, resolving `LOCAL_UPLOAD_DIR` with `path.resolve`; treat `ENOENT` as `null`. Corrupt data throws `InternalServerErrorException`.
- [ ] **Step 4: Run the tests, the full API suite and the typecheck.**
  Run: `pnpm --filter @ott/api exec vitest run && pnpm --filter @ott/api typecheck && pnpm --filter @ott/shared build`
  Expected: all green.
- [ ] **Step 5: Commit:** `feat(api): report the latest published Android app`.

### Task 7: Web download page `/app`

**Files:**
- Create: `apps/web/src/app/app/page.tsx`

**Interfaces:**
- Consumes: `AndroidAppInfo` from `@ott/shared` (Task 6); `api`, `ApiError` from `@/lib/api`; `TopNav`, `TabBar` from `@/projection/shell`; `Button` from `@/projection/ui`.
- Produces: a public route `/app`.

- [ ] **Step 1: Implement the page.** A `'use client'` component using React Query:
  - Query key `['mobile-app-android']`, function `api<AndroidAppInfo>('/mobile-app/android')`, `retry: false`. Not wrapped in `AuthGate`.
  - Same page shell as `my-list/page.tsx`: `TopNav`, `main` with `px-4 md:px-12`, `TabBar`.
  - **Loading:** a pulsing placeholder block.
  - **`ApiError` with status 404:** the text "The Android app isn't available yet."
  - **Any other error:** "Couldn't check for the Android app. Try again later."
  - **Success:**
    - Heading `Get the ${BRAND_NAME} app for Android`, with `BRAND_NAME = process.env.NEXT_PUBLIC_BRAND_NAME ?? 'Streamly'`.
    - A line `Version ${versionName} · ${(sizeBytes / 1_048_576).toFixed(1)} MB`.
    - `<a href={downloadUrl} download>` wrapping `<Button>Download for Android</Button>`.
    - An ordered list: "Open the downloaded file." / "If your phone asks, allow installing apps from this source." / "Tap Install, then open the app and sign in."
- [ ] **Step 2: Typecheck.** Run: `pnpm --filter @ott/web typecheck`. Expected: no errors. (Don't run `next lint`: the web app has no ESLint config, so it stops at an interactive setup prompt.)
- [ ] **Step 3: Commit:** `feat(web): add the Android app download page`.

### Task 8: Emulator verification and report

No code changes unless a check fails (then fix it, re-run the affected task's tests, and commit).

- [ ] **Step 1: Boot the phone emulator** `Medium_Phone_API_36.0`:
  `"$ANDROID_HOME"/emulator/emulator -avd Medium_Phone_API_36.0 -no-audio -no-boot-anim &`, then wait for `adb -e shell getprop sys.boot_completed` = `1`.
  Do not open Chrome: its first launch asks to accept Google's terms.
- [ ] **Step 2: Install the Task 5 APK** with `adb -e install -r /tmp/apk-out/live.ihub.revera-1.0.1.apk`, and check each item below with `adb -e exec-out screencap -p` screenshots:
  1. The launcher shows "Revera" with the lettermark icon.
  2. The site loads; the header and bottom nav are not under the status bar or gesture bar.
  3. Sign in → force-stop the app (`am force-stop live.ihub.revera`) → reopen: still signed in.
  4. Play a title → the full-screen button → full-screen landscape with the bars hidden → Back exits full-screen and portrait returns.
  5. Back steps through visited pages, and from the first page closes the app.
  6. `adb -e shell cmd connectivity airplane-mode enable`, then cold-start: the branded error page shows. Disable airplane mode → Retry → the site loads.
  7. A link to another host opens outside the app.
  8. **Review Focus 3:** build `VERSION_CODE=2 VERSION_NAME=1.0.2` with the same key, `adb install -r` it, and confirm you're still signed in.
  9. **Review Focus 1:** build with `APP_NAME="Rahil's TV"`, install it, and confirm the launcher label and the error page show the apostrophe.
- [ ] **Step 3: Check the endpoint and page locally.** Run the API with `LOCAL_UPLOAD_DIR` pointing at a temp dir holding a copy of `/tmp/apk-out`'s files under `apps/android/`, and curl it:
  - `curl -i localhost:4000/api/mobile-app/android` returns 200, `Cache-Control: no-store`, and a `downloadUrl`.
  - With the file removed, it returns 404.
- [ ] **Step 4: Run every suite.**
  `pnpm --filter @ott/mobile test && pnpm test && pnpm typecheck && git status --porcelain apps/mobile`
  Expected: green, and empty `git status` output.
- [ ] **Step 5: Shut down the emulator** (`adb -e emu kill`) and report to the user:
  - What passed, with screenshots.
  - Anything that failed and how it was fixed.
  - A reminder that boxes get the endpoint and the `/app` page only on their next normal redeploy.
