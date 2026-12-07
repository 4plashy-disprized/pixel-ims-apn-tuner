#!/usr/bin/env bash
# Manual build (no Gradle/AGP): aapt2 -> javac -> r8 -> package dex+jni -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")"

if [[ -z "${JAVA_HOME:-}" ]]; then
    if [[ -x "$HOME/.local/jdk25/bin/javac" ]]; then
        export JAVA_HOME="$HOME/.local/jdk25"
        export PATH="$JAVA_HOME/bin:$PATH"
    elif [[ -x "$HOME/.local/jdk21/bin/javac" ]]; then
        export JAVA_HOME="$HOME/.local/jdk21"
        export PATH="$JAVA_HOME/bin:$PATH"
    fi
fi

if [[ -n "${ANDROID_HOME:-}" ]]; then
    SDK="$ANDROID_HOME"
elif [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
    SDK="$ANDROID_SDK_ROOT"
elif [[ -d "$HOME/Android/Sdk" ]]; then
    SDK="$HOME/Android/Sdk"
else
    SDK="$HOME/Library/Android/sdk"
fi

BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-36/android.jar"
OUT=build
APK="${APK_OUT:-pixel-ims-apn-tuner.apk}"
MIN=31
# Keep targetSdk=34 for Android 12–17 compatibility (preserves boot ADB behavior across Android 14–17)
TARGET=34

semver_code() {
    if [[ "$1" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+) ]]; then
        echo $(( 10#${BASH_REMATCH[1]} * 10000 + 10#${BASH_REMATCH[2]} * 100 + 10#${BASH_REMATCH[3]} ))
    else
        echo 0
    fi
}

first_semver_tag() {
    local t
    while IFS= read -r t; do
        if [[ "$t" =~ ^v?([0-9]+\.[0-9]+\.[0-9]+([.-][0-9A-Za-z._-]+)?)$ ]]; then
            echo "${BASH_REMATCH[1]}"
            return 0
        fi
    done
    return 1
}

# Resolve VERSION_NAME (env -> newer of AndroidManifest.xml and highest reachable/HEAD semver git tag)
if [[ -z "${VERSION_NAME:-}" ]]; then
    MF_VER="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -n 1)"
    MF_VER="${MF_VER:-1.1.0}"
    HEAD_VER="$(git tag --points-at HEAD --sort=-v:refname 2>/dev/null | first_semver_tag || true)"
    TAG_VER="${HEAD_VER:-$(git tag --merged HEAD --sort=-v:refname 2>/dev/null | first_semver_tag || true)}"
    if [[ -n "$TAG_VER" && "$(semver_code "$TAG_VER")" -gt "$(semver_code "$MF_VER")" ]]; then
        VERSION_NAME="$TAG_VER"
    else
        VERSION_NAME="$MF_VER"
    fi
fi

# Resolve monotonic integer VERSION_CODE (env -> MAJOR*10000 + MINOR*100 + PATCH -> AndroidManifest.xml)
if [[ -z "${VERSION_CODE:-}" ]]; then
    CALC_CODE="$(semver_code "$VERSION_NAME")"
    if [[ "$CALC_CODE" -gt 0 ]]; then
        VERSION_CODE="$CALC_CODE"
    else
        VERSION_CODE="$(sed -n 's/.*android:versionCode="\([0-9]*\)".*/\1/p' AndroidManifest.xml | head -n 1)"
        VERSION_CODE="${VERSION_CODE:-10006}"
    fi
fi

rm -rf "$OUT"; mkdir -p "$OUT/classes"
LIBS=$(ls libs/*.jar | tr '\n' ':'); LIBS=${LIBS%:}

echo "[1/6] aapt2 compile + link + optimize (versionName=$VERSION_NAME, versionCode=$VERSION_CODE)"
cp -r res "$OUT/res"
python3 - "$OUT/res/raw/carrier_db.json" << 'PY'
import json, sys
p = sys.argv[1]
with open(p, "r", encoding="utf-8") as f:
    data = json.load(f)
with open(p, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
PY
"$BT/aapt2" compile --dir "$OUT/res" -o "$OUT/res.zip"
"$BT/aapt2" link -I "$AJ" \
  --manifest AndroidManifest.xml \
  --min-sdk-version $MIN --target-sdk-version $TARGET \
  --replace-version --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  "$OUT/res.zip" \
  --java "$OUT/gen" \
  -o "$OUT/linked.apk"
printf 'raw/carrier_db#no_path_shorten\n' > "$OUT/aapt2-optimize.cfg"
"$BT/aapt2" optimize \
  --collapse-resource-names \
  --deduplicate-entry-values \
  --shorten-resource-paths \
  --resources-config-path "$OUT/aapt2-optimize.cfg" \
  --enable-compact-entries \
  --enable-sparse-encoding \
  -o "$OUT/opt.apk" \
  "$OUT/linked.apk"

echo "[2/6] javac"
javac --release 17 -nowarn -cp "$AJ:$LIBS" -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java')

echo "[3/6] r8 (shrink + dex)"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 \
  --release \
  --dex \
  --min-api $MIN \
  --lib "$AJ" \
  --pg-conf proguard-rules.pro \
  --output "$OUT" \
  $(find "$OUT/classes" -name '*.class') libs/*.jar
ls "$OUT"/classes*.dex

echo "[4/6] package dex (Zopfli / max Deflate)"
python3 - "$OUT/opt.apk" "$OUT/base.apk" "$OUT"/classes*.dex << 'PY'
import os, shutil, subprocess, sys, zipfile, zlib

in_apk, out_apk = sys.argv[1], sys.argv[2]
dex_files = sys.argv[3:]
has_pigz = bool(shutil.which("pigz"))

class ZopfliCompressor:
    def __init__(self):
        self._buf = bytearray()
    def compress(self, data: bytes) -> bytes:
        self._buf.extend(data)
        return b""
    def flush(self) -> bytes:
        data = bytes(self._buf)
        c = zlib.compressobj(9, zlib.DEFLATED, -15)
        best = c.compress(data) + c.flush()
        if has_pigz and len(data) > 128:
            for extra in ([], ["-O"]):
                gz = subprocess.check_output(["pigz", "-11", *extra, "-n", "-c"], input=data)
                if gz[:3] == b"\x1f\x8b\x08" and gz[3] == 0:
                    raw = gz[10:-8]
                    if len(raw) < len(best) and zlib.decompress(raw, -15) == data:
                        best = raw
        return best

orig_get_compressor = zipfile._get_compressor
def custom_get_compressor(compress_type, compresslevel=None):
    if compress_type == zipfile.ZIP_DEFLATED:
        return ZopfliCompressor()
    return orig_get_compressor(compress_type, compresslevel)
zipfile._get_compressor = custom_get_compressor

with zipfile.ZipFile(in_apk, "r") as zin, zipfile.ZipFile(out_apk, "w") as zout:
    for info in zin.infolist():
        data = zin.read(info.filename)
        zi = zipfile.ZipInfo(filename=info.filename, date_time=(1981, 1, 1, 1, 1, 2))
        zi.external_attr = 0o644 << 16
        store = (info.filename == "resources.arsc" or info.compress_type == zipfile.ZIP_STORED)
        zi.compress_type = zipfile.ZIP_STORED if store else zipfile.ZIP_DEFLATED
        zout.writestr(zi, data)
    for dex_path in dex_files:
        dex_data = open(dex_path, "rb").read()
        zi = zipfile.ZipInfo(filename=os.path.basename(dex_path), date_time=(1981, 1, 1, 1, 1, 2))
        zi.external_attr = 0o644 << 16
        zi.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(zi, dex_data)
PY

echo "[5/6] zipalign"
"$BT/zipalign" -f -P 16 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[6/6] sign"
KS_PATH="${KEYSTORE_PATH:-$HOME/.android/pixel-ims-apn-tuner.keystore}"
KS_PASS_FILE="${KEYSTORE_PASS_FILE:-$HOME/.android/pixel-ims-apn-tuner.ks.pass}"
KS_ALIAS="${KEY_ALIAS:-pixelimsapntuner}"
if [[ "${REQUIRE_KEYSTORE:-0}" == "1" || "${REQUIRE_KEYSTORE:-}" == "true" ]]; then
    if [[ ! -f "$KS_PATH" || -z "${KEYSTORE_PASS:-}" ]]; then
        echo "ERROR: REQUIRE_KEYSTORE is enabled, but keystore ($KS_PATH) or KEYSTORE_PASS is missing." >&2
        echo "Refusing to generate a random ephemeral signing key." >&2
        exit 1
    fi
fi
if [[ -z "${KEYSTORE_PASS:-}" ]]; then
    if [[ ! -f "$KS_PASS_FILE" ]]; then
        mkdir -p "$(dirname "$KS_PASS_FILE")"
        umask 077
        head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 32 > "$KS_PASS_FILE"
    fi
    KEYSTORE_PASS="$(cat "$KS_PASS_FILE")"
fi
if [[ ! -f "$KS_PATH" ]]; then
    mkdir -p "$(dirname "$KS_PATH")"
    umask 077
    "${JAVA_HOME:+$JAVA_HOME/bin/}keytool" -genkeypair \
      -keystore "$KS_PATH" \
      -storetype PKCS12 \
      -storepass "$KEYSTORE_PASS" \
      -keypass "$KEYSTORE_PASS" \
      -alias "$KS_ALIAS" \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Pixel IMS APN Tuner, O=PixelIMS, C=US" >/dev/null 2>&1
    chmod 600 "$KS_PATH"
fi
rm -f "$APK"
"$BT/apksigner" sign \
  --v1-signing-enabled false \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks "$KS_PATH" \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:${KEY_PASS:-$KEYSTORE_PASS}" --ks-key-alias "$KS_ALIAS" \
  --out "$APK" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$APK"
echo "Done -> $(pwd)/$APK (v$VERSION_NAME / code $VERSION_CODE, $(wc -c < "$APK" | tr -d ' ') bytes)"
