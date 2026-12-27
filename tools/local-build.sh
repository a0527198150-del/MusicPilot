#!/bin/bash
# בנייה בלי Android SDK, מכלים שבמאגר הרשמי של אובונטו (aapt, dalvik-exchange, zipalign, apksigner, android-framework-res)
# ומ-Maven Central (מסגרת אנדרואיד של Robolectric, ProGuard). משמש לבדיקה מהירה; הבנייה הרשמית היא Gradle ב-GitHub.
# שימוש: tools/local-build.sh <תיקיית כלים> [apk]
set -e
export LC_ALL=C.UTF-8 JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dfile.encoding=UTF-8"
R=${1:?tools dir}; P=$(cd "$(dirname "$0")/.." && pwd); M=$P/app/src/main; O=$P/build/local
AA=$(ls $R/sdk/android-all-16-robolectric-*-2.jar); FW=/usr/share/android-framework-res/framework-res.apk
JB=$(dirname $(dirname $(readlink -f $(which javac))))/jmods/java.base.jmod
VC=$(grep -oP 'versionCode = \K\d+' $P/app/build.gradle.kts); VN=$(grep -oP 'versionName = "\K[^"]+' $P/app/build.gradle.kts)
rm -rf $O; mkdir -p $O/{gen,cls}
sed "s|<manifest |<manifest package=\"com.musicpilot.app\" android:versionCode=\"$VC\" android:versionName=\"$VN\" |" $M/AndroidManifest.xml > $O/AndroidManifest.xml
sed -i 's| tools:ignore="[^"]*"||; s|xmlns:tools="[^"]*"||' $O/AndroidManifest.xml
aapt package -f -M $O/AndroidManifest.xml -S $M/res -I $FW -J $O/gen -F $O/res.apk --min-sdk-version 21 --target-sdk-version 36
q(){ grep -v 'Picked up' || true; }
javac -encoding UTF-8 -nowarn -Xlint:-options --release 8 -d $O/cls -cp $AA $(find $M/java $O/gen -name '*.java') 2>&1 | q
[ "$2" = apk ] || exit 0
cat $P/app/proguard-rules.pro > $O/p.pro
cat >> $O/p.pro <<X
-injars $O/cls
-outjars $O/min.jar
-libraryjars $AA
-libraryjars $JB(!**.jar;!module-info.class)
-target 1.7
-dontwarn **
-optimizationpasses 5
-allowaccessmodification
-repackageclasses ''
-keep class com.musicpilot.app.App { <init>(); }
-keep class com.musicpilot.app.ui.MainActivity { <init>(); }
X
java -cp "$(echo $R/lib/*.jar | tr ' ' ':')" proguard.ProGuard @$O/p.pro 2>&1 | q | grep -v '^ProGuard' || true
dalvik-exchange --dex --min-sdk-version=21 --output=$O/classes.dex $O/min.jar 2>&1 | q
cp $O/res.apk $O/un.apk; (cd $O && zip -q -9 un.apk classes.dex)
zipalign -f -p 4 $O/un.apk $O/MusicPilot-unsigned.apk
ls -la $O/*.apk $O/classes.dex
