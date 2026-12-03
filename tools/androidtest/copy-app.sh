#!/bin/sh
# копия исходников приложения для Gradle: без package в манифесте и с catalog.json
set -e
HERE=$(cd "$(dirname "$0")" && pwd); ROOT="$HERE/../.."; OUT="$1"
rm -rf "$OUT"; mkdir -p "$OUT"
cp -r "$ROOT/android/src" "$ROOT/android/res" "$ROOT/android/assets" "$OUT/"
sed 's/ package="kz.drakkkkon.podpiski"//' "$ROOT/android/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
node -e 'process.stdout.write(JSON.stringify(require(process.argv[1])))' "$ROOT/catalog.js" > "$OUT/assets/catalog.json"
