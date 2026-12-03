#!/bin/sh
# Сборка APK без Gradle. Нужны: JDK, Android SDK (build-tools 35, platform android-35) и ключ подписи.
# SDK_BT=…/build-tools/35.0.0 SDK_JAR=…/platforms/android-35/android.jar KEYSTORE=…/key.jks KEYPASS=… sh build.sh out.apk
# SITE_URL — адрес сайта (по умолчанию https://drakkkkon.github.io/Moe_podpiski/)
set -e
OUT=$(realpath -m "$1")
cd "$(dirname "$0")"
SITE_URL=${SITE_URL:-https://drakkkkon.github.io/Moe_podpiski/}
T=$(mktemp -d)
mkdir -p "$T/assets" "$T/src/kz/drakkkkon/podpiski"
if [ -f ../index.html ]; then WEB=..; else WEB=../web; fi
(cd "$WEB" && cp index.html style.css app.js detect.js catalog.js mm-account.js icon.png "$T/assets/")
cp src/kz/drakkkkon/podpiski/NotifService.java "$T/src/kz/drakkkkon/podpiski/"
sed "s#@SITE_URL@#$SITE_URL#" src/kz/drakkkkon/podpiski/MainActivity.java > "$T/src/kz/drakkkkon/podpiski/MainActivity.java"
"$SDK_BT/aapt2" compile --dir res -o "$T/res.zip"
"$SDK_BT/aapt2" link -o "$T/base.apk" -I "$SDK_JAR" --manifest AndroidManifest.xml -A "$T/assets" --java "$T/gen" "$T/res.zip"
mkdir "$T/classes" "$T/dex"
javac -encoding utf-8 --release 11 -classpath "$SDK_JAR" -d "$T/classes" "$T"/src/kz/drakkkkon/podpiski/*.java "$T/gen/kz/drakkkkon/podpiski/R.java"
"$SDK_BT/d8" --release --min-api 26 --lib "$SDK_JAR" --output "$T/dex" $(find "$T/classes" -name '*.class')
(cd "$T/dex" && zip -q "$T/base.apk" classes.dex)
"$SDK_BT/zipalign" -f -p 4 "$T/base.apk" "$T/aligned.apk"
"$SDK_BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --out "$OUT" "$T/aligned.apk"
"$SDK_BT/apksigner" verify "$OUT"
echo "Готово: $OUT"
