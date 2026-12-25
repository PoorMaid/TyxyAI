#!/bin/sh
set -e
ROOT=$(cd "$(dirname "$0")" && pwd)
VER=${VER:-1.118}
NAME="蜥蜴AI-v$VER.apk"
PKG=com.tyxy.agent

if [ -n "$ANDBASE" ]; then
  BASE=$ANDBASE
elif [ -d "$ROOT/../buildenv" ]; then
  BASE=$(cd "$ROOT/../buildenv" && pwd)
elif [ -d "$ROOT/buildenv" ]; then
  BASE=$(cd "$ROOT/buildenv" && pwd)
else
  BASE=""
fi

if [ -z "$BASE" ] || [ ! -d "$BASE/bt/android-9" ]; then
  echo "缺少工具链：设 ANDBASE 指向含 bt/android-9、pf/android-11/android.jar、ecj.jar 的目录"
  exit 2
fi

BT=$BASE/bt/android-9
AJ=$BASE/pf/android-11/android.jar
ECJ=$BASE/ecj.jar
OUT=$ROOT/build

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$AJ" "$ECJ"; do
  if [ ! -e "$f" ]; then
    echo "工具缺失：$f"
    exit 2
  fi
done

rm -rf "$OUT" "$ROOT/cls"
mkdir -p "$OUT" "$ROOT/cls"

"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/raw.apk" -I "$AJ" --manifest "$ROOT/AndroidManifest.xml" -R "$OUT/res.zip" --auto-add-overlay

java -jar "$ECJ" -source 1.8 -target 1.8 -cp "$AJ:$ROOT/libs/shizuku-api.jar:$ROOT/libs/shizuku-provider.jar:$ROOT/libs/shizuku-aidl.jar:$ROOT/libs/shizuku-shared.jar:$ROOT/libs/dhizuku-api-j8.jar" -nowarn -d "$ROOT/cls" \
  "$ROOT"/src/com/tyxy/agent/*.java \
  "$ROOT"/src/com/tyxy/agent/*/*.java

python3 - "$ROOT/cls" "$OUT/cls.jar" <<'PY'
import os, sys, zipfile
src, dst = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as z:
    for root, dirs, files in os.walk(src):
        for f in files:
            p = os.path.join(root, f)
            z.write(p, os.path.relpath(p, src))
PY

mkdir -p "$OUT/dex"
"$BT/d8" --lib "$AJ" --min-api 23 --output "$OUT/dex" "$OUT/cls.jar" \
  "$ROOT/libs/shizuku-api.jar" "$ROOT/libs/shizuku-provider.jar" "$ROOT/libs/shizuku-aidl.jar" "$ROOT/libs/shizuku-shared.jar" "$ROOT/libs/dhizuku-api-j8.jar"

mkdir -p "$OUT/stage/assets"
cp "$OUT/dex/classes.dex" "$OUT/stage/classes.dex"
cp -r "$ROOT/assets/." "$OUT/stage/assets/"
cp "$OUT/raw.apk" "$OUT/step.apk"
(cd "$OUT/stage" && zip -q -r "$OUT/step.apk" classes.dex assets)

"$BT/zipalign" -f -p 4 "$OUT/step.apk" "$OUT/aligned.apk"

if [ ! -f "$ROOT/ks.p12" ]; then
  keytool -genkeypair -keystore "$ROOT/ks.p12" -storetype PKCS12 -alias agent \
    -storepass agentpass -keypass agentpass -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=tyxy, OU=AGENT, O=TYXY, L=GD, ST=GD, C=CN" >/dev/null 2>&1
fi

"$BT/apksigner" sign --ks "$ROOT/ks.p12" --ks-pass pass:agentpass --key-pass pass:agentpass \
  --ks-key-alias agent --min-sdk-version 30 --out "$OUT/$NAME" "$OUT/aligned.apk"

"$BT/aapt" dump badging "$OUT/$NAME" | head -1
echo "BUILD_OK $OUT/$NAME"
"$BT/apksigner" verify "$OUT/$NAME" && echo SIGN_OK