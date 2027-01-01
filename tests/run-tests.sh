#!/bin/bash
# 在 JVM 上用 Robolectric 运行数据层（QslDb / Backup）测试，无需连接手机。
# 依赖：JDK 17+、Maven（mvn）、aapt、Android SDK platform-34 android.jar。
set -e
cd "$(dirname "$0")/.."

ANDROID_JAR=${QSL_ANDROID_JAR:-/opt/android-sdk/platform-34/android-34/android.jar}
AAPT=${QSL_AAPT:-aapt}
if [ -n "$ANDROID_SDK_ROOT" ] && [ -f "$ANDROID_SDK_ROOT/platforms/android-34/android.jar" ]; then
  ANDROID_JAR=${QSL_ANDROID_JAR:-$ANDROID_SDK_ROOT/platforms/android-34/android.jar}
fi
SETTINGS_OPT=""
[ -n "$MAVEN_SETTINGS" ] && SETTINGS_OPT="-s $MAVEN_SETTINGS"

rm -rf tests/bin/gen tests/bin/classes && mkdir -p tests/bin/gen tests/bin/classes
# shellcheck disable=SC2086
mvn $SETTINGS_OPT -U -q -B -f tests/pom.xml \
  org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -Dmdep.outputFile=bin/cp.txt -Dmdep.includeScope=test

# Robolectric 4.12 运行期需要 androidx.test 的类，而它们只发布 .aar；自动提取其中的 classes.jar
ANDROIDX_DIR=tests/bin/androidx
mkdir -p "$ANDROIDX_DIR"
fetch_androidx() {
  local rel=$1 name=$2
  local out="$ANDROIDX_DIR/$name-classes.jar"
  if [ ! -f "$out" ]; then
    curl -sfL "https://dl.google.com/dl/android/maven2/$rel.aar" -o "$ANDROIDX_DIR/tmp.aar" \
      && unzip -o -q "$ANDROIDX_DIR/tmp.aar" classes.jar -d "$ANDROIDX_DIR/tmp" \
      && mv "$ANDROIDX_DIR/tmp/classes.jar" "$out"
    rm -rf "$ANDROIDX_DIR/tmp" "$ANDROIDX_DIR/tmp.aar"
  fi
}
fetch_androidx androidx/test/core/1.5.0/core-1.5.0 core
fetch_androidx androidx/test/monitor/1.6.0/monitor-1.6.0 monitor
fetch_androidx androidx/test/annotation/1.0.1/annotation-1.0.1 annotation
fetch_androidx androidx/test/services/storage/1.4.2/storage-1.4.2 storage
fetch_androidx androidx/tracing/tracing/1.0.0/tracing-1.0.0 tracing
fetch_androidx androidx/annotation/annotation-experimental/1.1.0/annotation-experimental-1.1.0 exp

ANDROIDX_CP=$(find "$ANDROIDX_DIR" -name '*.jar' | tr '\n' ':')
CP="$ANDROIDX_CP$(cat tests/bin/cp.txt)"
# 编译 src 使用非 stub 的 android-all
ANDROID_ALL=$(tr ':' '\n' < tests/bin/cp.txt | grep 'android-all.*\.jar$' | head -1)
COMPILE_CP="$ANDROID_ALL:$CP"

echo "== 1. aapt 生成 R.java =="
"$AAPT" package -f -m -J tests/bin/gen -M AndroidManifest.xml -S res -I "$ANDROID_JAR"

echo "== 2. javac 编译源码与测试 =="
javac -encoding UTF-8 -source 8 -target 8 \
  -classpath "$COMPILE_CP" -d tests/bin/classes \
  $(find src tests/bin/gen -name '*.java') \
  $(find tests/src -name '*.java')

echo "== 3. JUnit 运行测试 =="
java -Dqsl.hitokoto.offline=1 --add-opens java.base/java.io=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED -cp "tests/bin/classes:$CP" org.junit.runner.JUnitCore com.laowangbenzun.qslcard.BackupDbTest com.laowangbenzun.qslcard.ActivitySmokeTest com.laowangbenzun.qslcard.QsoToolsTest com.laowangbenzun.qslcard.AdifIOTest com.laowangbenzun.qslcard.MultiQsoCardTest com.laowangbenzun.qslcard.HyperUiMotionTest com.laowangbenzun.qslcard.Round29GearPowerTest com.laowangbenzun.qslcard.Round30HitokotoTest com.laowangbenzun.qslcard.Round31UxMotionTest com.laowangbenzun.qslcard.Round32VoiceFixesTest com.laowangbenzun.qslcard.Round33UpdateTest
