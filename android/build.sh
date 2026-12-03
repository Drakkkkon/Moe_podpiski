#!/bin/sh
# Сборка APK без Gradle. Нужны: JDK, Android SDK (build-tools 35, platform android-35) и ключ подписи.
# SDK_BT=…/build-tools/35.0.0 SDK_JAR=…/platforms/android-35/android.jar KEYSTORE=…/key.jks KEYPASS=… sh build.sh out.apk
# Нужен ещё node: из catalog.js сайта делается assets/catalog.json.
set -e
OUT=$(realpath -m "$1")
cd "$(dirname "$0")"
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir -p "$T/assets"
if [ -f ../catalog.js ]; then CATALOG=../catalog.js; else CATALOG=../web/catalog.js; fi
cp -r assets/. "$T/assets/"
node -e 'process.stdout.write(JSON.stringify(require(require("path").resolve(process.argv[1]))))' "$CATALOG" > "$T/assets/catalog.json"
"$SDK_BT/aapt2" compile --dir res -o "$T/res.zip"
"$SDK_BT/aapt2" link -o "$T/base.apk" -I "$SDK_JAR" --manifest AndroidManifest.xml -A "$T/assets" --java "$T/gen" "$T/res.zip"
mkdir "$T/classes" "$T/dex"
javac -encoding utf-8 --release 11 -classpath "$SDK_JAR" -d "$T/classes" $(find src -name '*.java') "$T/gen/kz/drakkkkon/podpiski/R.java"
"$SDK_BT/d8" --release --min-api 26 --lib "$SDK_JAR" --output "$T/dex" $(find "$T/classes" -name '*.class')
(cd "$T/dex" && zip -q "$T/base.apk" classes.dex)
"$SDK_BT/zipalign" -f -p 4 "$T/base.apk" "$T/aligned.apk"
"$SDK_BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --out "$OUT" "$T/aligned.apk"
"$SDK_BT/apksigner" verify "$OUT"
echo "Готово: $OUT"
