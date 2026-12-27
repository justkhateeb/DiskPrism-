# DiskPrism Android • Host Device QA & Native Rust Verification Guide

Because this cloud container has **no Android Emulator/KVM, no `adb` target, no Android NDK, and no Rust toolchain (`rustc`, `cargo`, `cargo-ndk`)**, device/emulator QA and native Rust compilation are honestly marked **Blocked** here. Run these exact commands on a local workstation with Android Studio + NDK + Rust installed.

## 1. Build Artifacts & Checksums

```bash
# Default mutation-enabled debug build (disposable emulator/test profile ONLY)
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

# Separate read-only review APK (applicationId = com.novarqsoft.diskprism.review)
./gradlew :app:assembleDebug -PreadOnlyReview=true
cp app/build/outputs/apk/debug/app-debug.apk artifacts/review/DiskPrism-read-only-review.apk
sha256sum artifacts/review/DiskPrism-read-only-review.apk

# Instrumentation test APK (compiles without device)
./gradlew :app:assembleDebugAndroidTest
```

## 2. Build & Verify Rust Native Library (16 KB page alignment)

```bash
# Pin compatible NDK & install targets once
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked

# Build arm64-v8a and x86_64 cdylibs with 16 KB LOAD segment alignment
cd rust/diskprism_core
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
  cargo ndk -t arm64-v8a -t x86_64 -o ../../app/src/main/jniLibs build --release
cd ../..

# Inspect ELF alignment on every packaged .so
unzip -l app/build/outputs/apk/debug/app-debug.apk | grep '\.so$'
readelf -l app/src/main/jniLibs/arm64-v8a/libdiskprism_core.so | grep LOAD
readelf -l app/src/main/jniLibs/x86_64/libdiskprism_core.so | grep LOAD
zipalign -c -P 16 -v 4 app/build/outputs/apk/debug/app-debug.apk
```

Every `LOAD` segment must show `Align 0x4000` (16384) or larger.

## 3. Run Instrumented QA Suite (API 30, 33, 34, and 16 KB Emulator)

Use **only disposable test media** on an isolated emulator or test profile.

```bash
# Install baseline read-only review build first and verify filesystem stays unchanged
adb install -r artifacts/review/DiskPrism-read-only-review.apk

# Install debug test APK + run MediaStore fixture & accounting invariants
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.DiskPrismFixtureTest

# Run native-only test on a verified 16 KB page-size emulator (fails if fallback runs)
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.DiskPrismNativeOnlyTest
```

## 4. Manual Device Matrix Required Before Release

1. **Permission states (API 30, 33, 34+)**: denied, partial photo/video access, full granted, revoked mid-session, SAF tree + MediaStore overlap, process kill & restart, stale URIs.
2. **Destructive test sequence (mutation-enabled test build only, disposable media)**:
   - Review → Cancel → Verify hashes unchanged
   - Retry → System Trash → Verify moved & unselected files untouched → Check trash reported separately from free space
   - Restore → Verify content hashes match pre-trash values
   - Lost permission, changed size/mtime on retained copy, interrupted confirmation, rapid double-tap, partial success
   - Permanent delete **only** on disposable writable non-directory SAF documents with explicit confirmation
3. **Visual screenshots & contact sheet**:
   - Capture 360 dp (`wm size 720x1560`) and S25 Ultra-like (`wm size 1440x3120`) screenshots across all 6 themes (`Porcelain`, `Graphite`, `OLED`, `Forest`, `Midnight`, `Sand`), plus `font_scale 2.0`, gesture nav insets, TalkBack order, and reduced motion.
   - Screens: first launch, partial access, active scan, dense map, rings, timeline, duplicate comparison, Before/Preview, receipt, empty history.
4. **Performance telemetry**: peak PSS/heap, frame timing (`dumpsys gfxinfo`), real scan duration, cancellation latency, and sustained thermal status (`dumpsys thermalservice`).
