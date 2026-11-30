# Per-customer Android app — design

Status: approved approach (Capacitor shell over the customer's own site), awaiting doc approval.
Planned by Opus; to be implemented by Sonnet from two plans (one per repo).

## Intent

Each customer of the OTT platform runs their own branded box (e.g. `http://revera.ihub.live`). Their viewers
should be able to install an Android app with the customer's name and icon, sign in, browse and watch —
the same experience as the website, but as an app on their phone. Viewers get the app by downloading an APK
from the customer's own site and installing it by hand. No app stores for now.

Success: an operator clicks one button in Jarvis; a few minutes later the customer's site has a download
page offering their own signed APK; a viewer installs it, signs in once, and stays signed in; video plays
full-screen in landscape; the phone's Back button behaves like in any other app.

## Goals

1. **One app per customer.** Each app has its own app ID, name, icon and server address baked in. Viewers type
   nothing. Two customers' apps can be installed on the same phone side by side.
2. **The app loads the customer's live site** inside a full-screen app window, so website changes reach
   phones instantly, with no reinstall.
3. **Behaves like an app, not a bookmark:** full-screen video in landscape, Back moves back through pages and
   closes the app from the first page, a branded "can't connect" screen with Retry when the box is
   unreachable, and no content under the status bar or gesture bar.
4. **One command builds a signed APK** for any customer (the contract between the two projects below).
5. **Jarvis does it with one click:** it builds the APK, keeps the signing key safe, and publishes the APK to
   the customer's box. The box serves a download page at `/app`.

## Non-goals (this round)

- iOS (iPhones can't sideload; it needs the App Store, which also needs HTTPS and likely the bundled-app approach).
- Google Play publishing.
- An in-app "update available" prompt. Content updates are live; the shell rarely changes. Viewers re-download
  from `/app` when told to.
- Push notifications, offline downloads, Chromecast, Picture-in-Picture.
- HTTPS on the boxes (a separate piece of work; see Constraints).
- Customer-specific colours or theming beyond icon and name.
- A "Get the app" link inside the website's menus (customers share the `/app` link themselves).

## Anti-goals (would make this a failure even if it technically works)

- **Losing a customer's signing key.** Without it, viewers can never install an update over their existing app.
  Keys must live where Jarvis's database backups cover them.
- **An APK that points at the wrong customer.** The build must verify the server address inside the finished APK.
- **Builds that dirty Jarvis's OTT checkout** (`OTT_REPO_PATH`, also used by `deploy.sh`). Everything a build
  generates must live in git-ignored paths.
- **Regressions on the web or TV apps, or on a box's HTTPS setup.** The web app gets one new page and the API
  one new public endpoint. `ops/deploy.sh` and nginx are not touched.

## Constraints and facts the design rests on (verified 2026-11-30)

- **Same origin.** Each box serves the website at `/` and the API at `/api/` (ops/nginx.conf). The web app's login
  is email + password, with the refresh token in an httpOnly, `SameSite=Lax` cookie on that same origin
  (apps/api/src/auth/refresh-cookie.util.ts). An app whose window loads that origin keeps cookies first-party,
  so **login needs no changes**. Android WebView persists cookies across app restarts.
- **The web app is already phone-aware.** It has a phone bottom nav (`md:hidden`) and small-screen styles in 23 files.
  The viewport meta does **not** set `viewport-fit=cover`.
- **Plain HTTP.** Boxes are `http://` only. Video manifests come from a separate Flussonic host, also over HTTP
  (e.g. `http://cdn.ihub.live:8082`). Images may come from other hosts too.
- **Capacitor 8.6.3** (current): Android minSdk 24, compile/target SDK 36, JDK 21, AGP 8.13, Gradle 8.14.3.
  - `server.url` ("load an external URL") is documented as "not intended for production". It works, but the
    Capacitor team doesn't treat it as a supported production mode. We pin exact versions so an upgrade can't
    change behaviour silently.
  - **Full-screen video is broken by default.** `BridgeWebChromeClient.onShowCustomView` immediately calls
    `callback.onCustomViewHidden()`, cancelling every HTML5 full-screen request. The web player uses
    `element.requestFullscreen()` (apps/web/src/components/player/VideoPlayer.tsx), so its full-screen button
    would do nothing.
  - **Back is broken without the App plugin:** `BridgeActivity` has no back handling, so Back finishes the
    activity from any page. **And broken with it:** `@capacitor/app`'s handler goes back when it can and
    otherwise does nothing, so Back never closes the app.
  - **Links:** a top-level navigation to another host opens the external browser; same host and scheme stays
    in-app. Subresources (XHR, images, iframes) are unaffected.
  - **`server.errorPath`:** a local HTML page shown when the main page fails to load. On Android it has no
    plugin access.
  - **System bars:** the `SystemBars` default insets handling keeps the WebView out of the system bars unless the
    page sets `viewport-fit=cover`, which this site doesn't.
- **Box file serving.** `/uploads/` is served with `Cache-Control: public, immutable` and a 30-day expiry. That's
  wrong for "latest app" metadata, so that comes from the API instead (A2). `deploy.sh`'s update path only
  writes the nginx config when it's missing, so a new nginx location would never reach existing boxes.
- **This Mac (current Jarvis host)** has Android SDK platforms 34–36, build-tools 36.0.0, Homebrew JDK 21
  (`/opt/homebrew/opt/openjdk@21`), keytool, and a phone emulator AVD `Medium_Phone_API_36.0`. When Jarvis moves to
  its own VPS it will need JDK 21 + Android SDK command-line tools (platform 36, build-tools 36), about 6 GB.

## Approaches considered

| | Approach | Trade-off | Verdict |
|---|---|---|---|
| 1 | **Capacitor app shell loading the customer's live site** (`server.url`) + a small native layer | Days of work, no web/API rework, instant content updates. Needs a connection to open; relies on a mode Capacitor doesn't officially support for production. | **Chosen** by the user |
| 2 | Bundle the web app inside the app (static export) | Capacitor's supported mode, App Store-friendly. Requires reworking 6 dynamic routes and the server-rendered pages, and replacing cookie login with token login across API and web. Weeks. | Rejected: not needed without the App Store |
| 3 | Trusted Web Activity (Chrome running the site full-screen) | Full-screen and Back work natively. Requires HTTPS + Digital Asset Links on every customer domain. | Rejected: blocked until boxes have HTTPS |

Also decided with the user: **one app per customer** (not one generic app that asks for the server address), and
viewers **download the APK from the customer's own site**.

## The design

Two projects, two plans. The build script, the box file layout and the `/api/mobile-app/android` endpoint are
the contract between them.

### Project A — OTT repo: the app, the build script, the download page

**A1. New workspace package `apps/mobile` (`@ott/mobile`)**, picked up by the existing `apps/*` pnpm workspace glob.

- Dependencies pinned to exact versions: `@capacitor/core`, `@capacitor/cli` and `@capacitor/android` 8.6.3.
  Dev: `@capacitor/assets` 4.0.0 and `sharp` (already used in the workspace) for icon rendering.
  **No `@capacitor/app`**: native code owns Back.
- `capacitor.config.ts` reads the customer values from environment variables, with dev defaults pointing at
  revera:
  - `appId` ← `APP_ID`, `appName` ← `APP_NAME`
  - `webDir: 'www'`
  - `server: { url: SERVER_URL, cleartext: true, errorPath: 'error.html' }`
  - `backgroundColor: '#050505'`, the web app's ink colour, so there's no white flash before the site paints
  - `android.appendUserAgent: 'OttAndroidApp/<versionName>'`, so the site can recognise the app later if needed
  - `webContentsDebuggingEnabled` only when `DEBUG_WEBVIEW=1`
- `www/index.html`: a minimal placeholder (Capacitor requires a webDir; never shown while `server.url` is set).
- `www/error.template.html` → the build renders it into the git-ignored `www/error.html`, with `__APP_NAME__` and
  `__SERVER_URL__` filled in. It shows the brand name, "Can't reach the server. Check your internet connection.",
  and a **Retry** button that runs `location.href = '__SERVER_URL__'`. Dark theme, inline CSS, no external assets.
- `android/` is created once with `npx cap add android` (run with `APP_ID=live.ihub.ottapp`, so the generated Java
  package matches the fixed namespace below) and **committed**. Customisations:
  - **`MainActivity.java`** (the native layer):
    - Installs a `FullscreenChromeClient` that extends `BridgeWebChromeClient` and overrides `onShowCustomView` /
      `onHideCustomView` *without* Capacitor's immediate cancel. On show: add the custom view full-size over the
      activity's decor view, hide the system bars (immersive), and request `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`.
      On hide: remove the view, restore the bars and the previous orientation, and call the stored callback.
    - Registers an `OnBackPressedCallback`, in this order:
      1. If a full-screen view is showing, exit full-screen.
      2. Else if the WebView can go back, go back.
      3. Else `finish()`.
  - **`app/build.gradle`** takes the customer values as Gradle properties, so no committed file changes per
    customer:
    - `applicationId` ← `-PappId` (default `live.ihub.revera`)
    - `versionCode` ← `-PversionCode` (default 1), `versionName` ← `-PversionName` (default `1.0.1`)
    - `resValue "string", "app_name"` ← `-PappName`; `app_name` and `title_activity_main` are removed from
      `strings.xml` to avoid duplicates
    - `namespace` stays fixed (`live.ihub.ottapp`); namespace and applicationId are independent in AGP
    - A release `signingConfig` from `-PkeystorePath`, `-PkeystorePassword` and `-PkeyAlias`
  - **`network_security_config.xml`**: `base-config cleartextTrafficPermitted="true"`, referenced from the
    manifest. Global rather than per-host, because video manifests and images come from hosts only the box
    knows (Flussonic host, artwork CDNs), and those change. Revisit when boxes get HTTPS.
  - Manifest: `android:screenOrientation` stays unspecified, so pages follow the device; only full-screen video
    forces landscape.
  - Launcher icons: the template's `mipmap-*` icons and splash images are **git-ignored and always generated**
    by the build, so builds never dirty the tree. The launch theme uses a solid `#050505` background; Android 12+
    shows the generated icon on it.
- **`scripts/build-android.sh`**, the contract with Jarvis:

  ```
  Required env:  APP_ID  APP_NAME  SERVER_URL  VERSION_CODE  VERSION_NAME
                 KEYSTORE_PATH  KEYSTORE_PASSWORD  KEY_ALIAS  OUT_DIR
  Optional env:  ICON_PATH (square PNG, >= 512 px; otherwise a lettermark is generated)
                 JAVA_HOME, ANDROID_HOME (needed in the environment either way)
  Output:        $OUT_DIR/<APP_ID>-<VERSION_NAME>.apk
                 $OUT_DIR/latest.json  {appId, appName, versionCode, versionName,
                                        file, sizeBytes, sha256, builtAt}
  Exit 0 only if every step and every check passed.
  ```

  Steps:
  1. Validate every input. Fail fast with a clear message, never print `KEYSTORE_PASSWORD`. `APP_ID` must be a
     valid Android application ID; `SERVER_URL` must be `http(s)://host[:port]` with no path; `VERSION_CODE` a
     positive integer.
  2. Take a lock (`mkdir` a lock directory inside `apps/mobile`; macOS has no `flock`) so two builds can't
     interleave in the shared checkout. Release it on exit.
  3. Install dependencies if `node_modules` is missing (`pnpm install --frozen-lockfile --filter @ott/mobile...`).
  4. Render the icon source: `ICON_PATH`, or a **lettermark** (`scripts/lettermark.mjs`, using sharp to render an
     SVG to PNG). The lettermark is the first letter of `APP_NAME` in white on the web accent red `#e50914`, at
     1024 px. Generate the Android icons with `@capacitor/assets` (Android only, icon background `#050505`).
  5. Render `www/error.html` from the template.
  6. `npx cap sync android` with the env values (writes `capacitor.config.json` into git-ignored assets).
  7. `./gradlew assembleRelease` with the `-P` properties.
  8. **Verify** the APK:
     - `apksigner verify` passes.
     - `aapt dump badging` shows `package: name='$APP_ID'` and the right `versionCode`.
     - `unzip -p … assets/capacitor.config.json` contains `"url": "$SERVER_URL"` (guards the "wrong customer" anti-goal).
  9. Copy the APK to `OUT_DIR` with the versioned name, and write `latest.json` (sha256, size).
- **`scripts/create-keystore.sh <path> <alias> <password>`**: a one-line `keytool -genkeypair` wrapper (PKCS12,
  RSA 4096, 100-year validity, CN = alias), used by Jarvis and by developers.
- **Git hygiene:** `.gitignore` entries for everything the build generates (`www/error.html`, generated mipmaps
  and splash images, Capacitor's own generated assets, the lock dir, `build/` outputs).

**A2. The box reports its latest app through the API. No nginx change.**

Why not a new nginx location: `deploy.sh`'s update path only writes the nginx config when it's missing (a
self-heal), and certbot edits that same file for HTTPS, so re-rendering it on every deploy could wipe a box's TLS
setup. The API, by contrast, ships with every normal redeploy.

- **APK files** live under the existing uploads folder, which nginx already serves at `/uploads/`:
  `/srv/ott/apps/api/uploads/apps/android/<appId>-<versionName>.apk`. The 30-day immutable cache there is fine,
  because every file name is versioned. nginx's default `mime.types` already serves `.apk` as
  `application/vnd.android.package-archive`.
- **`latest.json`** sits next to them: `/srv/ott/apps/api/uploads/apps/android/latest.json`, with the
  `latest.json` shape from A1. The browser never fetches it directly.
- **New public API endpoint** `GET /api/mobile-app/android` (`@Public()`, in a small new NestJS module):
  - Reads `latest.json` from `<LOCAL_UPLOAD_DIR>/apps/android/`.
  - Returns it plus `downloadUrl` (`<PUBLIC_ASSET_BASE_URL>/apps/android/<file>`) with `Cache-Control: no-store`.
  - Returns 404 when there's no file; 500 only for a corrupt file.
  - Unit-tested with a temp directory.
  - When `STORAGE_DRIVER` moves to S3 this needs revisiting; noted, not built.
- Boxes gain the endpoint and the `/app` page with a **normal redeploy**. `ops/deploy.sh` and `ops/nginx.conf`
  are untouched.

**A3. Web download page `/app`** (`apps/web/src/app/app/page.tsx`, a client page in the existing Projection design
system):

- Fetches `GET /api/mobile-app/android` through the web app's existing `api` helper.
- Shows the brand name (`NEXT_PUBLIC_BRAND_NAME`), the version, a **Download for Android** button (a plain link
  to the APK), the file size, and three short install steps ("Open the downloaded file → allow installing from
  this source if asked → Install").
- When `latest.json` is missing (404): "The Android app isn't available yet."
- Works without signing in.

**A4. Verification (Project A):** build a revera APK with a throwaway test keystore. Install it on the
`Medium_Phone_API_36.0` emulator and check each item:
- The app name and icon on the launcher.
- The site loads.
- Sign in, kill the app, reopen: still signed in.
- Header and bottom nav are not under the system bars.
- Video plays, and the full-screen button goes full-screen in landscape. Back exits full-screen first.
- Back navigates through pages and closes the app from the first page.
- With airplane mode on, the error page shows, and Retry recovers once it's off.
- A link to another site opens the external browser.
- The script's checks fail as intended when given a mismatched `SERVER_URL`, a missing env var, or a bad app ID.
- The repo's `git status` is unchanged after a build.
- The `/app` page renders with and without a `latest.json`, and the API endpoint returns 404 / the manifest /
  no-store headers as specified (unit test plus a curl check).
- The web app's tests and build still pass.

### Project B — Jarvis repo: "Build Android app"

- **Schema (Prisma):** `Deployment` gains:
  - `androidAppId String?`, set once at the first build and never changed afterwards
  - `androidKeystore Bytes?`, `androidKeystorePassword String?`
  - `androidVersionCode Int @default(0)`
  - `logo Bytes?`, `logoMime String?` (optional)

  New model `AndroidBuild { id, deploymentId, status (RUNNING|SUCCEEDED|FAILED), versionCode, versionName,
  logText, apkSha256?, apkSizeBytes?, startedAt, finishedAt? }`. Keys live in the database so the nightly
  `pg_dump` (Jarvis Phase 2) backs them up. Plaintext at rest, the same posture as the existing `contentApiKey`.
- **App ID derivation** (pure function, unit-tested): reverse the labels of `baseUrl`'s host.
  - Lower-case; replace characters outside `[a-z0-9_]` with `_`; prefix a label that starts with a digit
    with `a`; drop the port.
  - `http://revera.ihub.live` → `live.ihub.revera`.
  - A host that's an IP address → `live.ihub.app_<last two octets>`.
- **`src/lib/android-builder.ts`**, modelled on `provisioner.ts`:
  1. Refuse if any build is RUNNING; builds are global and one at a time, because they share one OTT checkout.
  2. Ensure `androidAppId`. Ensure a keystore: on the first build, generate it with `create-keystore.sh` and a
     random 32-character password, and store the bytes.
  3. Increment `androidVersionCode` atomically. `versionName = 1.0.<versionCode>`.
  4. Write the keystore (and logo, if any) to a private temp dir (mode 600), and spawn `build-android.sh` in
     `OTT_REPO_PATH` with the env contract plus `JAVA_HOME` and `ANDROID_HOME` from Jarvis's env.
  5. Stream output into `logText` with the keystore password redacted.
  6. On success:
     - Copy the APK into `JARVIS_DATA_DIR/android/<deploymentId>/` (keep the latest 3) for operator download.
     - Upload it over SSH with the same identity and known-hosts handling as the provisioner: create
       `/srv/ott/apps/api/uploads/apps/android/`, scp the APK, write `latest.json` last (so the page never
       points at a half-uploaded file), and prune to 3 APKs.
     - Mark the build SUCCEEDED, with sha256 and size.
  7. Any failure → FAILED with the log. Always delete the temp dir.
- **API routes:**
  - `POST /api/deployments/[id]/android-build`
  - `GET /api/deployments/[id]/android-builds/latest`
  - `GET /api/deployments/[id]/android-builds/[buildId]/apk` (operator download)
  - `PUT /api/deployments/[id]/logo` (multipart PNG, ≥ 512×512, ≤ 2 MB)
- **UI:** on each deployment, an "Android app" area with **Build Android app**, the last build's status / version /
  time, its log, **Download APK**, and the public link `<baseUrl>/app`. A logo upload goes next to the existing
  deployment editing.
- **Env:** `.env.example` gains `ANDROID_HOME`, `JAVA_HOME`, `JARVIS_DATA_DIR`.
- **Verification:**
  - Unit tests for app ID derivation, password redaction and the env the spawn receives.
  - An end-to-end build for revera from the UI.
  - The APK downloads from Jarvis and from `http://revera.ihub.live/app` (after the box is redeployed with Plan A's code).
  - A second build installs over the first on the emulator, with sign-in kept, which proves the key and
    version handling work.

## Order and dependencies

1. **Plan A** (OTT repo) first. It produces working APKs from the command line straight away, which you can
   share by hand.
2. **Plan B** (Jarvis) builds on the script contract, the box file layout, the API endpoint and the `/app` page
   from Plan A. A box needs a normal redeploy (to get the endpoint and the page) before publishing to it works.

## Calls made by Opus (check these)

1. Global cleartext rather than a per-host allowlist (reason under A1).
2. No `@capacitor/app`; native code owns Back, including closing the app from the first page.
3. Full-screen video forces landscape; ordinary pages follow the device's rotation.
4. Lettermark icon (white initial on `#e50914`) when a customer has no logo.
5. Download page at `/app`; APKs under the box's existing uploads folder (`/uploads/apps/android/`), "latest"
   reported by a new public API endpoint rather than a new nginx location; keep the latest 3 versions.
6. One signing key per customer, stored in Jarvis's database.
7. `versionName = 1.0.<build number>`; the app ID comes from the reversed host and never changes after the first build.
8. Builds run one at a time.

## Left to the builder

The exact Projection styling of the `/app` page; Jarvis's UI placement within its existing deployments page
patterns; log formatting.
