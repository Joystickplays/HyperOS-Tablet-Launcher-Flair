#!/bin/bash
# Builds build/LauncherFlair.apk with the Android SDK alone (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
BT=$SDK/build-tools/36.0.0
JAR=$SDK/platforms/android-36/android.jar
JAVAC="javac -nowarn -Xlint:-options -source 11 -target 11"

rm -rf build && mkdir -p build/stubs build/classes build/dex build/test
javac -d build/test src/dev/flair/launcher/Spring.java test/SpringCheck.java
java -ea -cp build/test dev.flair.launcher.SpringCheck

$JAVAC -cp "$JAR" -d build/stubs $(find stubs -name '*.java')
$JAVAC -cp "$JAR:build/stubs" -d build/classes $(find src -name '*.java')
# Stubs stay off the dex: the framework provides the real Xposed classes.
"$BT/d8" --release --min-api 34 --lib "$JAR" --classpath build/stubs --output build/dex $(find build/classes -name '*.class')
"$BT/aapt2" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml -A assets \
    --min-sdk-version 34 --target-sdk-version 34
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out build/LauncherFlair.apk build/aligned.apk
echo "built build/LauncherFlair.apk"
