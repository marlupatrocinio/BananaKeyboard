#!/usr/bin/env bash
# Builds the app with the Android SDK's own tools and a JDK; no Gradle.
#   bash build.sh                       test build, signed with a throwaway key made in out/;
#                                      an app of its own, "BananaKeyboard test", beside the released one
#   KEYSTORE=/path/key.jks bash build.sh   release build; asks for the key's password
set -euo pipefail
KEYSTORE="${KEYSTORE:+$(realpath "$KEYSTORE")}"
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${LOCALAPPDATA:-$HOME}/Android/Sdk}"
if command -v cygpath >/dev/null; then SDK="$(cygpath -m "$SDK")"; KEYSTORE="${KEYSTORE:+$(cygpath -m "$KEYSTORE")}"; fi
export JAVA_HOME="${JAVA_HOME:-C:/Program Files/Android/Android Studio/jbr}"; J="$JAVA_HOME/bin"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$(ls "$SDK"/platforms/*/android.jar | sort -V | head -1)"
VERSION="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)"
rm -rf out/build; mkdir -p out/build/classes
"$BT/aapt2" compile --dir res -o out/build/res.zip
MANIFEST=AndroidManifest.xml; RENAME=()
if [ -z "$KEYSTORE" ]; then
  MANIFEST=out/build/AndroidManifest.xml; RENAME=(--rename-manifest-package dev.bananakeyboard.test)
  sed 's/android:label="BananaKeyboard"/android:label="BananaKeyboard test"/' AndroidManifest.xml > "$MANIFEST"
fi
"$BT/aapt2" link -I "$JAR" --manifest "$MANIFEST" ${RENAME[@]+"${RENAME[@]}"} -A assets -o out/build/base.apk out/build/res.zip
"$J/javac" -Xlint:-options -source 17 -target 17 -encoding UTF-8 -cp "$JAR" -d out/build/classes src/dev/bananakeyboard/*.java
"$J/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 30 --lib "$JAR" --output out/build $(find out/build/classes -name '*.class')
python -c "import zipfile;z=zipfile.ZipFile('out/build/base.apk','a',zipfile.ZIP_DEFLATED);z.write('out/build/classes.dex','classes.dex')"
"$BT/zipalign" -f 4 out/build/base.apk out/build/aligned.apk
sign() { "$J/java" -jar "$BT/lib/apksigner.jar" sign "$@" out/build/aligned.apk; }
if [ -n "$KEYSTORE" ]; then
  APK="out/BananaKeyboard-$VERSION.apk"
  sign --ks "$KEYSTORE" --out "$APK"
else
  APK="out/BananaKeyboard-$VERSION-test.apk"
  [ -f out/debug.jks ] || "$J/keytool" -genkeypair -keystore out/debug.jks -storepass android -keypass android -alias debug -keyalg RSA -validity 10000 -dname "CN=Debug" 2>/dev/null
  sign --ks out/debug.jks --ks-pass pass:android --out "$APK"
fi
"$J/java" -jar "$BT/lib/apksigner.jar" verify "$APK"
sha256sum "$APK"
