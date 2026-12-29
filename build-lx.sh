#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"

ANDROID_JAR="${ANDROID_JAR:?set ANDROID_JAR=/path/to/android.jar}"
LX_API="${LX_API:-$ROOT/libs/libxposed-api-102.jar}"
D8_JAR="${D8_JAR:?set D8_JAR=/path/to/d8.jar}"
SIGNER="${SIGNER:-}"
DEST="${DEST:-$ROOT/dist}"

OUT="$ROOT/out-lx"
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/signed" "$DEST"
cd "$ROOT"

[ -f "$LX_API" ] || { echo "missing $LX_API (libxposed api 102 classes.jar)"; exit 1; }

echo "[1/6] aapt package"
cp AndroidManifest.xml "$OUT/AndroidManifest.xml"
aapt package -f -M "$OUT/AndroidManifest.xml" -S res -I "$ANDROID_JAR" \
  -J "$OUT/gen" -F "$OUT/base.apk" --min-sdk-version 27 --target-sdk-version 34

echo "[2/6] javac"
find lxsrc "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -source 8 -target 8 -nowarn -encoding UTF-8 \
  -classpath "$ANDROID_JAR:$LX_API" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "[3/6] d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
java -cp "$D8_JAR" com.android.tools.r8.D8 \
  --min-api 27 --lib "$ANDROID_JAR" --release \
  --output "$OUT/dex" $(cat "$OUT/classes.txt")

echo "[4/6] pack"
python3 - "$OUT" "$ROOT" <<'PY'
import sys, zipfile, os
out, root = sys.argv[1], sys.argv[2]
base = os.path.join(out, 'base.apk')
tmp = os.path.join(out, 'packed.apk')
with zipfile.ZipFile(base) as zin, zipfile.ZipFile(tmp, 'w') as zout:
    for it in zin.infolist():
        data = zin.read(it.filename)
        ct = zipfile.ZIP_STORED if it.filename == 'resources.arsc' else zipfile.ZIP_DEFLATED
        zi = zipfile.ZipInfo(it.filename)
        zi.compress_type = ct
        zout.writestr(zi, data)
    zout.write(os.path.join(out, 'dex', 'classes.dex'), 'classes.dex', compress_type=zipfile.ZIP_DEFLATED)
    for f in ('module.prop', 'java_init.list', 'scope.list'):
        zout.write(os.path.join(root, 'lxmeta', 'META-INF', 'xposed', f),
                   'META-INF/xposed/' + f, compress_type=zipfile.ZIP_DEFLATED)
os.replace(tmp, base)
PY

echo "[5/6] zipalign"
zipalign -p -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[6/6] sign / output"
if [ -n "$SIGNER" ] && [ -f "$SIGNER" ]; then
  mkdir -p "$OUT/signed"
  java -jar "$SIGNER" -a "$OUT/aligned.apk" --allowResign -o "$OUT/signed" > "$OUT/sign.log" 2>&1 || { cat "$OUT/sign.log"; exit 1; }
  SIGNED="$(find "$OUT/signed" -name '*.apk' | head -1)"
  cp -f "$SIGNED" "$DEST/CDRProbe-v1.1.apk"
else
  cp -f "$OUT/aligned.apk" "$DEST/CDRProbe-v1.1-unsigned.apk"
fi
ls -l "$DEST"
