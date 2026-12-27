#!/usr/bin/env bash
set -e

VERSION="$1"
NOTES="$2"
APP_NAME="Router-Portal"

if [ -z "$VERSION" ] || [ -z "$NOTES" ]; then
  echo "Usage: bash release.sh <version> \"<release notes>\""
  exit 1
fi

APK_PATH="$HOME/storage/downloads/${APP_NAME}-v${VERSION}.apk"

if [ ! -f "$APK_PATH" ]; then
  echo "Error: $APK_PATH not found."
  echo "Export app-release.apk to Download/${APP_NAME}-v${VERSION}.apk first."
  exit 1
fi

git add .
git commit -m "v${VERSION}: ${NOTES}"
git push origin main

gh release create "v${VERSION}" "$APK_PATH" \
  --title "v${VERSION}" \
  --notes "$NOTES"

echo "Published v${VERSION} to GitHub Releases!"
