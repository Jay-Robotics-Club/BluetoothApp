#!/bin/bash
# Builds the APK on Ubuntu/Debian without Android Studio.
# Needs: sudo apt install openjdk-17-jdk aapt dalvik-exchange apksigner zipalign libandroid-23-java
# Signing: set KEYSTORE, KS_PASS and KS_ALIAS to your own keystore (never commit it).
set -e
AJ=/usr/lib/android-sdk/platforms/android-23/android.jar
: "${KEYSTORE:?Set KEYSTORE=/path/to/your.keystore}"; : "${KS_PASS:?Set KS_PASS}"; KS_ALIAS=${KS_ALIAS:-jrc}
rm -rf build gen obj && mkdir -p build gen obj
aapt package -f -M AndroidManifest.xml -S res -I $AJ -J gen -F build/unsigned.apk --min-sdk-version 21 --target-sdk-version 34
javac -nowarn -source 8 -target 8 -bootclasspath $AJ -encoding UTF-8 -d obj $(find gen src -name '*.java')
dalvik-exchange --dex --min-sdk-version=21 --output=build/classes.dex obj
(cd build && aapt add unsigned.apk classes.dex >/dev/null && zipalign -f 4 unsigned.apk aligned.apk)
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" --ks-pass pass:"$KS_PASS" --out build/JayRobotics_BT_Controller.apk build/aligned.apk
echo "Built build/JayRobotics_BT_Controller.apk"
