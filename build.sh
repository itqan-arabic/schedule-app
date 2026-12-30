#!/bin/bash
set -euo pipefail
export JAVA_HOME=$HOME/workspace/android-tools/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/workspace/android-tools/sdk
BT=$SDK/build-tools/34.0.0
APP=$HOME/workspace/teacher-schedule-app
cd "$APP"
rm -rf build && mkdir -p build/compiled build/classes build/dex build/gen
$BT/aapt2 compile --dir res -o build/compiled/res.zip
$BT/aapt2 link -o build/unsigned.apk -I $SDK/platforms/android-34/android.jar --manifest AndroidManifest.xml build/compiled/res.zip --java build/gen --min-sdk-version 24 --target-sdk-version 34 --version-code 50 --version-name 4.11.0 -A assets
find src build/gen -name '*.java' > build/sources.txt
$JAVA_HOME/bin/javac -encoding UTF-8 -source 8 -target 8 -cp $SDK/platforms/android-34/android.jar:libs/extracted/classes.jar -d build/classes @build/sources.txt
$BT/d8 --release --lib $SDK/platforms/android-34/android.jar --min-api 24 --output build/dex $(find build/classes -name '*.class') libs/extracted/classes.jar
cd build && zip -q unsigned.apk -j dex/classes*.dex && cd ..
mkdir -p build/lib/arm64-v8a build/lib/armeabi-v7a
cp libs/extracted/jni/arm64-v8a/*.so build/lib/arm64-v8a/
cp libs/extracted/jni/armeabi-v7a/*.so build/lib/armeabi-v7a/
cd build && zip -q -0 -r unsigned.apk lib && cd ..
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks teacher-schedule.keystore --ks-key-alias teacherschedule --ks-pass "pass:$(cat keystore-password.txt)" --key-pass "pass:$(cat keystore-password.txt)" --out teacher-schedule.apk build/aligned.apk
$BT/apksigner verify --verbose teacher-schedule.apk
echo BUILD_OK
