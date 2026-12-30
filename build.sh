#!/bin/sh
set -e
export PATH=/tmp/jdk-17.0.2/bin:$PATH
BT=/tmp/sdkroot/android-14
AJ=/tmp/sdkroot/android-34/android.jar
cd /tmp/fm
rm -rf build gen
mkdir -p build gen

$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk \
  --manifest AndroidManifest.xml \
  -I "$AJ" \
  -R build/res.zip \
  --java gen \
  --min-sdk-version 21 \
  --target-sdk-version 34 \
  --version-code 20 \
  --version-name 1.9.3 \
  --auto-add-overlay

find src gen -name '*.java' > build/srcs.txt
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ" -classpath "$AJ" -d build/classes @build/srcs.txt

find build/classes -name '*.class' > build/classes.txt
mkdir -p build/dex
$BT/d8 --lib "$AJ" --min-api 21 --output build/dex @build/classes.txt

cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -X ../unsigned.apk classes.dex)

$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
echo "BUILD OK"
