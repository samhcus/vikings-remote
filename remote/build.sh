#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK installation}"
: "${REMOTE_KEYSTORE:?Set REMOTE_KEYSTORE to your private PKCS12 signing file}"
: "${REMOTE_KEYSTORE_PASS:?Set the signing password in the environment}"
SDK_PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
SDK_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
mkdir -p build/classes build/dex build/test
javac -source 8 -target 8 -d build/test src/us/samhc/vikingsremote/Sessions.java src/us/samhc/vikingsremote/LocalServer.java src/us/samhc/vikingsremote/EveningRules.java src/us/samhc/vikingsremote/VideoLinks.java src/us/samhc/vikingsremote/TimerGuard.java src/us/samhc/vikingsremote/PhotoRules.java src/us/samhc/vikingsremote/BackgroundStore.java tests/CoreTest.java tests/EveningTest.java tests/PhotoTest.java src/us/samhc/vikingsremote/KodiWire.java tests/KodiWireTest.java
java -cp build/test us.samhc.vikingsremote.CoreTest
java -cp build/test us.samhc.vikingsremote.EveningTest
java -cp build/test us.samhc.vikingsremote.PhotoTest
java -cp build/test us.samhc.vikingsremote.KodiWireTest
"$SDK_TOOLS/aapt" package -f -M AndroidManifest.xml -S res -A web -I "$SDK_PLATFORM" -F build/resources.apk
javac -source 8 -target 8 -classpath "$SDK_PLATFORM" -d build/classes src/us/samhc/vikingsremote/*.java
mapfile -t REMOTE_CLASSES < <(find build/classes -name '*.class' -type f)
"$SDK_TOOLS/d8" --min-api 25 --lib "$SDK_PLATFORM" --output build/dex "${REMOTE_CLASSES[@]}"
cp build/resources.apk build/unsigned.apk
zip -q -j build/unsigned.apk build/dex/classes.dex
"$SDK_TOOLS/zipalign" -p -f 4 build/unsigned.apk build/aligned.apk
"$SDK_TOOLS/apksigner" sign --ks "$REMOTE_KEYSTORE" --ks-type PKCS12 --ks-pass env:REMOTE_KEYSTORE_PASS --key-pass env:REMOTE_KEYSTORE_PASS --out build/vikings-remote.apk build/aligned.apk
"$SDK_TOOLS/apksigner" verify --verbose build/vikings-remote.apk
(cd build && sha256sum vikings-remote.apk > vikings-remote.apk.sha256)
