#!/usr/bin/env bash
# 不依赖 Gradle：aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK:-$HOME/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJAR="$SDK/platforms/android-34/android.jar"
OUT=build
NAME=seawater-tv.apk

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"
JAVAC="$JAVA_HOME/bin/javac"
KEYTOOL="$JAVA_HOME/bin/keytool"

if [ ! -x "$BT/aapt2" ] || [ ! -f "$AJAR" ]; then
  echo "找不到 Android SDK 34（$SDK）。" >&2
  echo "需要 platforms;android-34 和 build-tools;34.0.0，可用 ANDROID_SDK 指定路径。" >&2
  exit 1
fi
if [ ! -x "$JAVAC" ]; then
  echo "找不到 JDK 17（JAVA_HOME=$JAVA_HOME）。" >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/6] 资源编译"
"$BT/aapt2" compile --dir app/res -o "$OUT/res.zip"

echo "[2/6] 资源链接"
"$BT/aapt2" link -o "$OUT/base.apk" \
  -I "$AJAR" \
  --manifest app/AndroidManifest.xml \
  -R "$OUT/res.zip" \
  --java "$OUT/gen" \
  --min-sdk-version 21 --target-sdk-version 34 \
  --auto-add-overlay

echo "[3/6] Java 编译"
find app/src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" -nowarn -source 8 -target 8 -classpath "$AJAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "[4/6] dex"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --lib "$AJAR" --min-api 21 --output "$OUT/dex" @"$OUT/classes.txt"

echo "[5/6] 打包"
cp "$OUT/base.apk" "$OUT/app-unsigned.apk"
( cd "$OUT/dex" && zip -q -j "../app-unsigned.apk" classes.dex )
"$BT/zipalign" -f 4 "$OUT/app-unsigned.apk" "$OUT/app-aligned.apk"

echo "[6/6] 签名"
if [ ! -f keystore.jks ]; then
  "$KEYTOOL" -genkeypair -keystore keystore.jks -alias seawater \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass seawater -keypass seawater \
    -dname "CN=Seawater TV, O=Home, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:seawater --key-pass pass:seawater \
  --out "$NAME" "$OUT/app-aligned.apk"

echo "OK -> $NAME"
ls -lh "$NAME"
