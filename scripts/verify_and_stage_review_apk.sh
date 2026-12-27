#!/usr/bin/env bash
set -euo pipefail

# Verifies and stages EXACTLY ONE read-only DiskPrism review APK plus metadata:
#   DiskPrism-read-only-review.apk
#   SHA256SUMS
#   BUILD-INFO.txt
#   INSTALL.md
#
# Never falls back to a standard debug or mutation-enabled APK.

APK_INPUT="${1:-app/build/outputs/apk/debug/app-debug.apk}"
STAGING_DIR="${2:-artifacts/staging}"
SOURCE_SHA="${3:-local-uncommitted}"
RUN_ID="${4:-local}"
EXPECTED_PACKAGE="com.novarqsoft.diskprism.review"
EXPECTED_LABEL="DiskPrism Review"
MIN_SDK_EXPECTED="30"

if [[ ! -f "$APK_INPUT" ]]; then
  echo "ERROR: Expected read-only review APK not found at: $APK_INPUT" >&2
  exit 1
fi

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$SDK_ROOT" || ! -d "$SDK_ROOT/build-tools" ]]; then
  echo "ERROR: ANDROID_SDK_ROOT/build-tools not available." >&2
  exit 1
fi

BUILD_TOOLS_DIR="$(find "$SDK_ROOT/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
AAPT2="$BUILD_TOOLS_DIR/aapt2"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"
ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"

for tool in "$AAPT2" "$APKSIGNER" "$ZIPALIGN"; do
  if [[ ! -x "$tool" ]]; then
    echo "ERROR: Required Android build tool missing or not executable: $tool" >&2
    exit 1
  fi
done

echo "=== Verifying APK with apksigner ==="
CERT_OUT="$("$APKSIGNER" verify --print-certs "$APK_INPUT")"
echo "$CERT_OUT"
SIGNER_SHA256="$(printf '%s\n' "$CERT_OUT" | awk -F': ' '/certificate SHA-256 digest:/ {print $NF; exit}')"
if [[ -z "$SIGNER_SHA256" ]]; then
  echo "ERROR: Could not extract signer SHA-256 fingerprint." >&2
  exit 1
fi

echo "=== Verifying manifest & badging with aapt2 ==="
BADGING="$("$AAPT2" dump badging "$APK_INPUT")"
PKG_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -n 1)"
VERSION_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -n 1)"
MIN_SDK="$(printf '%s\n' "$BADGING" | sed -n "s/^minSdkVersion:'\([^']*\)'.*/\1/p" | head -n 1)"
if [[ -z "$MIN_SDK" ]]; then
  MIN_SDK="$(printf '%s\n' "$BADGING" | sed -n "s/^sdkVersion:'\([^']*\)'.*/\1/p" | head -n 1)"
fi
TARGET_SDK="$(printf '%s\n' "$BADGING" | sed -n "s/^targetSdkVersion:'\([^']*\)'.*/\1/p" | head -n 1)"
APP_LABEL="$(printf '%s\n' "$BADGING" | sed -n "s/^application-label:'\([^']*\)'.*/\1/p" | head -n 1)"

echo "Package: $PKG_NAME (expected: $EXPECTED_PACKAGE)"
echo "Label:   $APP_LABEL (expected: $EXPECTED_LABEL)"
echo "Version: $VERSION_NAME"
echo "SDK:     min=$MIN_SDK target=$TARGET_SDK"

if [[ "$PKG_NAME" != "$EXPECTED_PACKAGE" ]]; then
  echo "ERROR: Wrong applicationId '$PKG_NAME'. Refusing to stage non-review APK." >&2
  exit 1
fi
if [[ "$APP_LABEL" != "$EXPECTED_LABEL" ]]; then
  echo "ERROR: Expected launcher label '$EXPECTED_LABEL', got '$APP_LABEL'." >&2
  exit 1
fi
if [[ "$MIN_SDK" != "$MIN_SDK_EXPECTED" ]]; then
  echo "ERROR: Expected minSdkVersion '$MIN_SDK_EXPECTED', got '$MIN_SDK'." >&2
  exit 1
fi

if printf '%s\n' "$BADGING" | grep -q "android.permission.INTERNET"; then
  echo "ERROR: Forbidden INTERNET permission detected in final APK!" >&2
  exit 1
fi

XMLTREE="$("$AAPT2" dump xmltree "$APK_INPUT" --file AndroidManifest.xml)"
if ! printf '%s\n' "$XMLTREE" | grep -q "allowBackup.*=false"; then
  echo "ERROR: android:allowBackup=false not verified in merged manifest!" >&2
  exit 1
fi

echo "=== Verifying 16 KB zipalign ==="
"$ZIPALIGN" -c -P 16 4 "$APK_INPUT"

echo "=== Inspecting packaged native libraries ==="
NATIVE_LIBS="$(python3 - "$APK_INPUT" <<'PY'
import struct, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    sos = sorted(n for n in z.namelist() if n.endswith(".so"))
    if not sos:
        print("NONE")
    for name in sos:
        data = z.read(name)
        ei_class = data[4]
        aligns = []
        if ei_class == 2:
            e_phoff, = struct.unpack_from("<Q", data, 32)
            e_phentsize, e_phnum = struct.unpack_from("<HH", data, 54)
            for i in range(e_phnum):
                off = e_phoff + i * e_phentsize
                p_type, = struct.unpack_from("<I", data, off)
                if p_type == 1:
                    p_align, = struct.unpack_from("<Q", data, off + 48)
                    aligns.append(p_align)
        else:
            e_phoff, = struct.unpack_from("<I", data, 28)
            e_phentsize, e_phnum = struct.unpack_from("<HH", data, 42)
            for i in range(e_phnum):
                off = e_phoff + i * e_phentsize
                p_type, = struct.unpack_from("<I", data, off)
                if p_type == 1:
                    p_align, = struct.unpack_from("<I", data, off + 28)
                    aligns.append(p_align)
        bad = [a for a in aligns if a < 16384]
        status = "OK_16KB" if not bad else f"FAIL_ALIGN_{bad}"
        print(f"{name}: {status} aligns={[hex(a) for a in aligns]}")
        if bad:
            sys.exit(2)
PY
)"
echo "$NATIVE_LIBS"
if printf '%s\n' "$NATIVE_LIBS" | grep -q "libdiskprism_core.so"; then
  ACTIVE_BACKEND="Rust JNI (libdiskprism_core.so packaged)"
else
  ACTIVE_BACKEND="Pure-Kotlin BLAKE3 fallback (libdiskprism_core.so not packaged)"
fi

echo "=== Staging allowlisted review bundle in $STAGING_DIR ==="
rm -rf "$STAGING_DIR"
mkdir -p "$STAGING_DIR"
TARGET_APK="$STAGING_DIR/DiskPrism-read-only-review.apk"
cp -f "$APK_INPUT" "$TARGET_APK"

APK_BYTES="$(wc -c < "$TARGET_APK" | tr -d ' ')"
JAVA_VER="$(java -version 2>&1 | head -n 1)"
BUILD_TOOLS_VER="$(basename "$BUILD_TOOLS_DIR")"

(
  cd "$STAGING_DIR"
  sha256sum "DiskPrism-read-only-review.apk" > "SHA256SUMS"
  sha256sum -c "SHA256SUMS"
)
APK_SHA256="$(awk '{print $1}' "$STAGING_DIR/SHA256SUMS")"

cat > "$STAGING_DIR/BUILD-INFO.txt" <<EOF
App: DiskPrism Read-Only Review Build
Package ID: $PKG_NAME
Launcher Label: $APP_LABEL
Version Name: $VERSION_NAME
Min SDK: $MIN_SDK
Target SDK: $TARGET_SDK
Read-Only Mode: READ_ONLY_REVIEW=true (mutations, restore, cache clear, and write grants blocked)
Active Hashing Backend: $ACTIVE_BACKEND
INTERNET Permission: absent (verified via aapt2)
allowBackup: false (verified via aapt2)
16 KB zipalign: verified (zipalign -c -P 16 4)
Packaged Native Libraries:
$NATIVE_LIBS
Source SHA: $SOURCE_SHA
Workflow Run ID: $RUN_ID
APK File: DiskPrism-read-only-review.apk
APK Size (bytes): $APK_BYTES
APK SHA-256: $APK_SHA256
Signer Certificate SHA-256: $SIGNER_SHA256
Java: $JAVA_VER
Android Build-Tools: $BUILD_TOOLS_VER
EOF

cat > "$STAGING_DIR/INSTALL.md" <<'EOF'
# Installing DiskPrism Read-Only Review APK

This bundle contains ONLY the isolated read-only review build (`com.novarqsoft.diskprism.review`).
Trash, restore, permanent delete, cache clear, and SAF write grants are disabled at the execution layer.

## 1. Verify Checksum Before Installing

- Linux/macOS: `sha256sum -c SHA256SUMS`
- Windows PowerShell: `Get-FileHash .\DiskPrism-read-only-review.apk -Algorithm SHA256`

Confirm the hash matches `SHA256SUMS` and `BUILD-INFO.txt`.

## 2. Install Only the `.review` Package

```bash
adb install DiskPrism-read-only-review.apk
```

Or copy `DiskPrism-read-only-review.apk` to your test phone and open it to sideload.
The app installs side-by-side as **DiskPrism Review** (`com.novarqsoft.diskprism.review`) without replacing any mutation-enabled build (`com.novarqsoft.diskprism`).

## 3. Debug Signer Mismatch Warning

If a previous `.review` build was installed using a different debug keystore (for example, an ephemeral CI debug keystore vs. your local keystore), Android rejects the upgrade with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Do **not** blindly clear personal data or uninstall unrelated apps — manually inspect which `.review` build is installed and remove only `com.novarqsoft.diskprism.review` if you explicitly want to replace it.
EOF

echo "=== Verifying staged file allowlist ==="
STAGED_FILES="$(find "$STAGING_DIR" -maxdepth 1 -type f -printf '%f\n' | sort)"
echo "$STAGED_FILES"
EXPECTED_LIST="$(printf 'BUILD-INFO.txt\nDiskPrism-read-only-review.apk\nINSTALL.md\nSHA256SUMS')"
if [[ "$STAGED_FILES" != "$EXPECTED_LIST" ]]; then
  echo "ERROR: Staging directory contains unexpected files!" >&2
  exit 1
fi
echo "OK: Review bundle verified and staged at $STAGING_DIR"
