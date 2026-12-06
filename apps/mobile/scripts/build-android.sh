#!/usr/bin/env bash
# Builds one customer's signed APK. All inputs come from the environment (see the contract in
# docs/superpowers/plans/2026-11-30-android-app.md). Never `set -x` in here and never echo
# KEYSTORE_PASSWORD: Jarvis streams this script's output into a log the browser can read.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

step() { printf '\n==> %s\n' "$1"; }
die() { printf 'error: %s\n' "$1" >&2; exit 1; }

step "Validate inputs"
[ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ] || die "JAVA_HOME must point at a JDK 21 install"
[ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/build-tools" ] || die "ANDROID_HOME must point at an Android SDK with build-tools"
node scripts/cli.mjs validate
[ "${DEBUG_WEBVIEW:-}" = "1" ] && echo "warning: DEBUG_WEBVIEW=1, WebView debugging is ON in this build"
export PATH="$JAVA_HOME/bin:$PATH"

step "Take the build lock"
if ! mkdir .build-lock 2>/dev/null; then
  die "another build is running (if none is, delete apps/mobile/.build-lock)"
fi
TMP_CONFIG=""
cleanup() {
  [ -n "$TMP_CONFIG" ] && rm -f "$TMP_CONFIG"
  rmdir .build-lock 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 1' INT TERM HUP

if [ ! -d node_modules ]; then
  step "Install dependencies"
  pnpm install --frozen-lockfile --filter '@ott/mobile...'
fi

step "Generate launcher icons"
node scripts/cli.mjs icon assets-src
npx @capacitor/assets generate --android --assetPath assets-src \
  --iconBackgroundColor '#050505' --iconBackgroundColorDark '#050505'

step "Render the offline error page"
node scripts/cli.mjs error-page

step "Sync Capacitor"
npx cap sync android

step "Assemble the release APK"
APP_NAME_ESCAPED="$(node --input-type=module -e "
import { androidStringEscape } from './scripts/lib.mjs';
process.stdout.write(androidStringEscape(process.env.APP_NAME.trim()));
")"
rm -f android/app/build/outputs/apk/release/*.apk
android/gradlew -p android assembleRelease \
  -PappId="$APP_ID" \
  -PappName="$APP_NAME_ESCAPED" \
  -PversionCode="$VERSION_CODE" \
  -PversionName="$VERSION_NAME"

step "Verify the APK"
APK=android/app/build/outputs/apk/release/app-release.apk
[ -f "$APK" ] || die "Gradle did not produce a signed release APK"
BUILD_TOOLS="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)"
"$BUILD_TOOLS/apksigner" verify "$APK"
BADGING="$("$BUILD_TOOLS/aapt2" dump badging "$APK")"
case "$BADGING" in
  *"name='$APP_ID'"*) ;;
  *) die "APK package name is not $APP_ID" ;;
esac
case "$BADGING" in
  *"versionCode='$VERSION_CODE'"*) ;;
  *) die "APK versionCode is not $VERSION_CODE" ;;
esac
TMP_CONFIG="$(mktemp)"
unzip -p "$APK" assets/capacitor.config.json > "$TMP_CONFIG"
node scripts/cli.mjs check-config "$TMP_CONFIG"

step "Publish to OUT_DIR"
mkdir -p "$OUT_DIR"
APK_NAME="$(node --input-type=module -e "
import { apkFileName } from './scripts/lib.mjs';
process.stdout.write(apkFileName(process.env.APP_ID, process.env.VERSION_NAME));
")"
cp "$APK" "$OUT_DIR/$APK_NAME"
node scripts/cli.mjs manifest "$OUT_DIR/$APK_NAME"

echo
echo "Built $OUT_DIR/$APK_NAME"
