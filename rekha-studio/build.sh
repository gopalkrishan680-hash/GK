#!/usr/bin/env bash
# Rebuilds Rekha Studio from base/Rekha-Studio-1.1.apk with the web app in ./assets.
# Needs: java, apktool.jar, Android build-tools (zipalign + apksigner), and a keystore.
#   APKTOOL=/path/apktool.jar BUILD_TOOLS=/path/build-tools/34 KEYSTORE=/path/rekha.jks KS_PASS=... ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
VERSION_CODE=${VERSION_CODE:-4}; VERSION_NAME=${VERSION_NAME:-1.2.1}
OUT=${OUT:-Rekha-Studio-$VERSION_NAME.apk}
WORK=$(mktemp -d)
java -jar "$APKTOOL" d -s -f -o "$WORK/app" base/Rekha-Studio-1.1.apk >/dev/null
rm -rf "$WORK/app/assets" && cp -r assets "$WORK/app/assets"
sed -i "s/versionCode: .*/versionCode: $VERSION_CODE/; s/versionName: .*/versionName: $VERSION_NAME/" "$WORK/app/apktool.yml"
java -jar "$APKTOOL" b -o "$WORK/unsigned.apk" "$WORK/app" >/dev/null
"$BUILD_TOOLS/zipalign" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --out "$OUT" "$WORK/aligned.apk"
rm -f "$OUT.idsig"; rm -rf "$WORK"
echo "Built $OUT"
