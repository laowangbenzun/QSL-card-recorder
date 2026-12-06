#!/bin/bash
set -e
SDK=/opt/android-sdk
AJ=$SDK/platform-34/android-34/android.jar
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/gen build/classes build/dex


echo "== 0. 检查 Activity 是否都在清单里 =="
python3 - <<'PYEOF'
import glob, os, re, sys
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
if ! javac -source 8 -target 8 -bootclasspath "$AJ" -classpath "$AJ" \
  -d build/classes $(find src build/gen -name '*.java') > build/javac.log 2>&1; then
  grep -v "warning:" build/javac.log || true
  echo "javac 编译失败"
  exit 1
fi
grep -v "warning:" build/javac.log || true

echo "== 3. d8 转 dex =="
java -cp "$SDK/r8.jar" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$AJ" --output build/dex $(find build/classes -name '*.class')

echo "== 4. aapt 打包 =="
aapt package -f -M AndroidManifest.xml -S res -I "$AJ" -F build/app-unsigned.apk
(cd build/dex && aapt add ../app-unsigned.apk classes.dex)

echo "== 5. 对齐与签名 =="
zipalign -f 4 build/app-unsigned.apk build/app-aligned.apk
KS=keystore/release.jks
KS_PASS=qslcard2026
KS_ALIAS=qslcard
if [ -f "$KS" ]; then
  echo "使用正式签名: $KS_ALIAS ($KS)"
  apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --ks-key-alias "$KS_ALIAS" \
    --key-pass "pass:$KS_PASS" --out build/toolbox.apk build/app-aligned.apk
else
  echo "未找到 keystore.properties，使用临时调试签名（每次构建都不同，不能覆盖安装）"
  keytool -genkeypair -keystore build/debug.keystore \
    -alias androiddebugkey -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" 2>/dev/null
  apksigner sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out build/toolbox.apk build/app-aligned.apk
fi
apksigner verify build/toolbox.apk && echo "签名 OK"

echo "== 结果 =="
ls -lh build/toolbox.apk
