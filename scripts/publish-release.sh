#!/usr/bin/env bash
set -euo pipefail

FLAVOR="${KASAKU_FLAVOR:-dev}"
if [[ "$FLAVOR" == "oss" ]]; then
  REPO="${KASAKU_RELEASE_REPO:-Mhoseaaa/kasaku-app}"
  GRADLE_TASK="assembleOssRelease"
  APK_SRC="app/build/outputs/apk/oss/release/app-oss-release.apk"
  UPLOAD_NAME="kasaku-oss-release.apk"
else
  REPO="${KASAKU_RELEASE_REPO:-Mhoseaaa/kasaku-releases}"
  GRADLE_TASK="assembleDevRelease"
  APK_SRC="app/build/outputs/apk/dev/release/app-dev-release.apk"
  UPLOAD_NAME="app-release.apk"
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$ROOT_DIR"

export JAVA_HOME="${JAVA_HOME:-/Users/user/Library/Java/JavaVirtualMachines/corretto-21.0.6/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/Users/user/Library/Android/sdk}"

VERSION_CODE=$(grep -E "versionCode\s*=" app/build.gradle.kts | head -n1 | sed -E 's/[^0-9]//g')
VERSION_NAME=$(grep -E "versionName\s*=" app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')
TAG="v${VERSION_NAME}"

GRADLE_ARGS=()
if [[ "$FLAVOR" == "dev" ]]; then
  IS_PRIVATE=$(gh api "repos/${REPO}" --jq '.private' 2>/dev/null || echo "false")
  if [[ "$IS_PRIVATE" != "true" ]]; then
    GRADLE_ARGS+=("-PKASAKU_OMIT_EMBEDDED_SECRETS=true")
    echo "Public repo detected (${REPO}): omitting local.properties Sheets defaults from dev APK."
  fi
fi

echo "Building Kasaku ${TAG} (versionCode=${VERSION_CODE}, flavor=${FLAVOR})..."
./gradlew "$GRADLE_TASK" ${GRADLE_ARGS[@]+"${GRADLE_ARGS[@]}"}

if [[ "$FLAVOR" == "dev" ]]; then
  IS_PRIVATE=$(gh api "repos/${REPO}" --jq '.private' 2>/dev/null || echo "false")
  if [[ "$IS_PRIVATE" != "true" ]]; then
    BC_FILE="app/build/generated/source/buildConfig/dev/release/id/kasaku/app/BuildConfig.java"
    if ! grep -q 'DEFAULT_SHEETS_BRIDGE_URL = "";' "$BC_FILE" || ! grep -q 'DEFAULT_SHEETS_BRIDGE_SECRET = "";' "$BC_FILE" || ! grep -q 'DEFAULT_GITHUB_UPDATE_TOKEN = "";' "$BC_FILE"; then
      echo "ERROR: Refusing to publish dev APK — non-empty Sheets URL/secret or GitHub token detected in ${BC_FILE}!"
      exit 1
    fi
    echo "Secret check PASSED: BuildConfig Sheets defaults are empty."
  fi
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
cp "$APK_SRC" "$TMP_DIR/$UPLOAD_NAME"

SHA256=$(shasum -a 256 "$TMP_DIR/$UPLOAD_NAME" | awk '{print $1}')

NOTES="${1:-Kasaku ${TAG} (${FLAVOR}) release}
versionCode: ${VERSION_CODE}
flavor: ${FLAVOR}
sha256: ${SHA256}"

echo "Publishing ${TAG} (${UPLOAD_NAME}) to ${REPO}..."
if gh release view "$TAG" --repo "$REPO" >/dev/null 2>&1; then
  gh release upload "$TAG" "$TMP_DIR/$UPLOAD_NAME" --repo "$REPO" --clobber
  gh release edit "$TAG" --repo "$REPO" --notes "$NOTES"
else
  gh release create "$TAG" "$TMP_DIR/$UPLOAD_NAME" \
    --repo "$REPO" \
    --title "Kasaku ${TAG}" \
    --notes "$NOTES"
fi

echo "Published ${TAG} cleanly to https://github.com/${REPO}/releases/tag/${TAG}"
