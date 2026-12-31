#!/usr/bin/env bash
# Build item-reminder.apk with plain javac + aapt2 + d8 + zipalign + apksigner.
# Requirements: JDK 17, Android build-tools 35, platform android-35 (android.jar).
#
#   export JAVA_HOME=/path/to/jdk17
#   export ANDROID_BUILD_TOOLS=/path/to/build-tools/35.0.0
#   export ANDROID_JAR=/path/to/platforms/android-35/android.jar
#   export KEYSTORE=/path/to/item-reminder-release.keystore
#   export KEYSTORE_PASSWORD='your keystore password'
#   export KEY_ALIAS=itemreminder
#   ./build.sh
#
# Signing credentials are read from the environment only; never hard-code
# the keystore password in this script or commit it with the source.
set -euo pipefail
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-}"
if [ -n "$JAVA_HOME" ]; then
  JAVAC="$JAVA_HOME/bin/javac"; KEYTOOL="$JAVA_HOME/bin/keytool"; export PATH="$JAVA_HOME/bin:$PATH"
else
  JAVAC=javac; KEYTOOL=keytool
fi
BT="${ANDROID_BUILD_TOOLS:?set ANDROID_BUILD_TOOLS to your build-tools dir}"
ANDROID_JAR="${ANDROID_JAR:?set ANDROID_JAR to platforms/android-35/android.jar}"

# Sign with the release keystore (100-year validity). Credentials come from
# the environment so the password never lives in the source tree.
if [ -z "${KEYSTORE:-}" ] || [ -z "${KEYSTORE_PASSWORD:-}" ] || [ -z "${KEY_ALIAS:-}" ]; then
  echo "error: signing environment variables are not set." >&2
  echo "usage:" >&2
  echo "  export KEYSTORE=/path/to/item-reminder-release.keystore" >&2
  echo "  export KEYSTORE_PASSWORD='your keystore password'" >&2
  echo "  export KEY_ALIAS=itemreminder" >&2
  echo "  ./build.sh" >&2
  exit 1
fi
if [ ! -f "$KEYSTORE" ]; then
  echo "error: keystore not found: $KEYSTORE" >&2
  exit 1
fi

rm -rf build
mkdir -p build/gen build/classes build/dex

"$BT/aapt2" compile --dir res -o build/compiled_res.zip
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  -o build/unsigned.apk build/compiled_res.zip --java build/gen

find src build/gen -name '*.java' > build/sources.txt
"$JAVAC" -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" -d build/classes @build/sources.txt

"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex \
  $(find build/classes -name '*.class')

cp build/unsigned.apk build/with-dex.apk
(cd build/dex && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 build/with-dex.apk build/aligned.apk

"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASSWORD \
  --ks-key-alias "$KEY_ALIAS" --key-pass env:KEYSTORE_PASSWORD \
  --out build/item-reminder.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/item-reminder.apk
echo "Built build/item-reminder.apk"
