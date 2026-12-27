#!/usr/bin/env bash
set -euo pipefail

# Separate disposable fixture helper kept OUTSIDE shipping Android source sets.
# Usage:
#   scripts/seed_disposable_fixtures.sh seed   <emulator-serial>
#   scripts/seed_disposable_fixtures.sh verify <emulator-serial> <hashes-file>

MODE="${1:-}"
SERIAL="${2:-}"
HASH_FILE="${3:-}"
REMOTE_ROOT="/sdcard/Download/DiskPrismQA"

if [[ -z "$MODE" || -z "$SERIAL" ]]; then
  echo "Usage: $0 <seed|verify> <emulator-serial> [hashes-file]" >&2
  exit 1
fi

if [[ "$SERIAL" != emulator-* ]]; then
  echo "ERROR: Refusing to modify fixtures on non-emulator serial: '$SERIAL'" >&2
  exit 1
fi

if [[ "$MODE" == "seed" ]]; then
  TMPDIR="$(mktemp -d)"
  trap 'rm -rf "$TMPDIR"' EXIT

  # Duplicate synthetic payload (deterministic bytes, small enough for fast CI)
  python3 - "$TMPDIR" <<'PY'
import os, sys
d = sys.argv[1]
os.makedirs(os.path.join(d, "empty_folder"), exist_ok=True)
data_a = (b"DISKPRISM_QA_DUP_BLOCK_" * 4096)[:65536]
data_prefix = data_a[:-1] + b"X"
open(os.path.join(d, "dup_photo_1.bin"), "wb").write(data_a)
open(os.path.join(d, "dup_photo_2.bin"), "wb").write(data_a)
open(os.path.join(d, "same_prefix_diff.bin"), "wb").write(data_prefix)
open(os.path.join(d, "sample_video_stub.mp4"), "wb").write(b"\x00\x00\x00\x18ftypmp42" + b"\x00" * 4096)
PY

  adb -s "$SERIAL" shell "rm -rf '$REMOTE_ROOT' && mkdir -p '$REMOTE_ROOT/empty_folder'"
  for f in dup_photo_1.bin dup_photo_2.bin same_prefix_diff.bin sample_video_stub.mp4; do
    adb -s "$SERIAL" push "$TMPDIR/$f" "$REMOTE_ROOT/$f" > /dev/null
  done
  adb -s "$SERIAL" shell "sha256sum '$REMOTE_ROOT'/*" | tr -d '\r' | sort
elif [[ "$MODE" == "verify" ]]; then
  if [[ -z "$HASH_FILE" || ! -f "$HASH_FILE" ]]; then
    echo "ERROR: Missing reference hashes file: $HASH_FILE" >&2
    exit 1
  fi
  AFTER="$(adb -s "$SERIAL" shell "sha256sum '$REMOTE_ROOT'/*" | tr -d '\r' | sort)"
  BEFORE="$(sort "$HASH_FILE")"
  if [[ "$BEFORE" != "$AFTER" ]]; then
    echo "ERROR: Disposable fixture hashes changed during read-only run!" >&2
    diff -u <(printf '%s\n' "$BEFORE") <(printf '%s\n' "$AFTER") || true
    exit 1
  fi
  echo "OK: All disposable fixture hashes unchanged."
else
  echo "ERROR: Unknown mode '$MODE'" >&2
  exit 1
fi
