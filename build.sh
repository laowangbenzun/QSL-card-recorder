#!/bin/bash
set -e
cd "$(dirname "$0")"

# SDK 路径：可用环境变量覆盖，兼容 /opt/android-sdk 旧布局与标准 Android SDK 布局
SDK=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android-sdk}}
if [ -n "$QSL_ANDROID_JAR" ]; then
  AJ="$QSL_ANDROID_JAR"
elif [ -f "$SDK/platform-34/android-34/android.jar" ]; then
  AJ="$SDK/platform-34/android-34/android.jar"
else
  AJ="$SDK/platforms/android-34/android.jar"
fi
if [ -n "$QSL_R8_JAR" ]; then
  R8="$QSL_R8_JAR"
elif [ -f "$SDK/r8.jar" ]; then
  R8="$SDK/r8.jar"
else
  R8=$(find "$SDK/build-tools" -name d8.jar 2>/dev/null | sort -V | tail -1)
fi

# 若 PATH 中找不到 aapt / zipalign / apksigner，从 SDK build-tools 里补
if ! command -v aapt >/dev/null 2>&1 && [ -d "$SDK/build-tools" ]; then
  BT_DIR=$(find "$SDK/build-tools" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -1)
  [ -n "$BT_DIR" ] && export PATH="$BT_DIR:$PATH"
fi

[ -f "$AJ" ] || { echo "找不到 android.jar（API 34）：$AJ（可设 ANDROID_SDK_ROOT 或 QSL_ANDROID_JAR）"; exit 1; }
[ -f "$R8" ] || { echo "找不到 r8.jar / d8.jar（可设 QSL_R8_JAR）"; exit 1; }

VER_NAME=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)
[ -n "$VER_NAME" ] || VER_NAME=unknown
APK_OUT="build/QSL卡片记录-${VER_NAME}.apk"

rm -rf build && mkdir -p build/gen build/classes build/dex
echo "== 0. 检查 Activity 是否都在清单里 =="
python3 - <<'PYEOF'
import glob, os, sys
man = open('AndroidManifest.xml').read()
missing = []
for f in glob.glob('src/com/laowangbenzun/qslcard/*Activity.java'):
    name = os.path.basename(f)[:-5]
    if '.' + name not in man:
        missing.append(name)
if missing:
    print('清单缺少 Activity: ' + ', '.join(missing))
    sys.exit(1)
print('清单检查通过')
PYEOF

echo "== 1. aapt 生成 R.java =="
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$AJ"

echo "== 2. javac 编译 =="
if ! javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ" -classpath "$AJ" \
  -d build/classes $(find src build/gen -name '*.java') > build/javac.log 2>&1; then
  grep -v "warning:" build/javac.log || true
  echo "javac 编译失败"
  exit 1
fi
grep -v "warning:" build/javac.log || true

echo "== 3. d8 转 dex =="
java -cp "$R8" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$AJ" --output build/dex $(find build/classes -name '*.class')

echo "== 4. aapt 打包 =="
aapt package -f -M AndroidManifest.xml -S res -I "$AJ" -F build/app-unsigned.apk
(cd build/dex && aapt add ../app-unsigned.apk classes.dex)

echo "== 5. 对齐与签名 =="
zipalign -f 4 build/app-unsigned.apk build/app-aligned.apk

# 签名配置优先级：环境变量 > keystore/keystore.properties > 默认值
KS=${QSL_KS_PATH:-keystore/release.jks}
KS_PASS=${QSL_KS_PASS:-}
KS_KEY_PASS=${QSL_KEY_PASS:-}
KS_ALIAS=${QSL_KS_ALIAS:-qslcard}
if [ -f keystore/keystore.properties ]; then
  PROP_KS=$(sed -n 's/^storeFile=\(.*\)$/\1/p' keystore/keystore.properties | tail -1)
  PROP_PASS=$(sed -n 's/^storePassword=\(.*\)$/\1/p' keystore/keystore.properties | tail -1)
  PROP_KEYPASS=$(sed -n 's/^keyPassword=\(.*\)$/\1/p' keystore/keystore.properties | tail -1)
  PROP_ALIAS=$(sed -n 's/^keyAlias=\(.*\)$/\1/p' keystore/keystore.properties | tail -1)
  [ -n "$PROP_KS" ] && [ "${QSL_KS_PATH+x}" = "" ] && KS="$PROP_KS"
  [ -z "$KS_PASS" ] && [ -n "$PROP_PASS" ] && KS_PASS="$PROP_PASS"
  [ -z "$KS_KEY_PASS" ] && [ -n "$PROP_KEYPASS" ] && KS_KEY_PASS="$PROP_KEYPASS"
  [ -n "$PROP_ALIAS" ] && KS_ALIAS="$PROP_ALIAS"
fi
[ -z "$KS_KEY_PASS" ] && KS_KEY_PASS="$KS_PASS"

if [ "$QSL_DEBUG" = "1" ]; then
  KS=""
fi

if [ -f "$KS" ]; then
  if [ -z "$KS_PASS" ]; then
    echo "找到正式密钥库 $KS，但未提供签名密码。"
    echo "请用环境变量传入：QSL_KS_PASS=密码 ./build.sh"
    echo "或在 keystore/keystore.properties（已被 gitignore）中配置 storePassword / keyAlias。"
    exit 1
  fi
  echo "使用正式签名: $KS_ALIAS ($KS)"
  apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --ks-key-alias "$KS_ALIAS" \
    --key-pass "pass:$KS_KEY_PASS" --out "$APK_OUT" build/app-aligned.apk
else
  if [ "$QSL_DEBUG" = "1" ]; then
    echo "已指定 QSL_DEBUG=1，使用固定调试签名（keystore/debug.keystore，可重复覆盖安装测试包）"
  else
    echo "未找到正式密钥库，使用本地固定调试签名（keystore/debug.keystore，可重复覆盖安装）"
  fi
  mkdir -p keystore
  DBG_KS=keystore/debug.keystore
  if [ ! -f "$DBG_KS" ]; then
    keytool -genkeypair -keystore "$DBG_KS" \
      -alias androiddebugkey -storepass android -keypass android \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=CN" 2>/dev/null
  fi
  apksigner sign --ks "$DBG_KS" --ks-pass pass:android --ks-key-alias androiddebugkey \
    --key-pass pass:android --out "$APK_OUT" build/app-aligned.apk
fi

apksigner verify "$APK_OUT" && echo "签名 OK"
echo "== 结果 =="
ls -lh "$APK_OUT"
if command -v sha256sum >/dev/null 2>&1; then
  sha256sum "$APK_OUT" > "$APK_OUT.sha256"
  cat "$APK_OUT.sha256"
fi
