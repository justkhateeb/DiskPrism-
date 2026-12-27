# DiskPrism for Android — Architecture, Permissions & Missing Tooling Report

## 1. Environment & Isolation Summary
- **Project**: `DiskPrism` (`com.novarqsoft.diskprism`, `namespace = com.example`, `minSdk = 30`, `targetSdk = 37`, `compileSdk = 37`).
- **Missing external paths (read-only inputs unavailable in cloud container)**:
  - `D:\.gemini\antigravity\scratch\diskprism` (Windows DiskPrism source)
  - `E:\NOVARQSOFT` (official NovarqSoft brand assets/logo)
  - Mitigation: Implemented a temporary clean typographic wordmark (`DiskPrism · NovarqSoft`) and flat geometric prism icon (adaptive vector + PNG fallbacks). Replace `res/drawable/ic_launcher_foreground.xml` and `DiskPrismWordmark` once official assets are provided.
- **Missing native build tooling in cloud container**:
  - Android NDK, `rustc`, `cargo`, `cargo-ndk`, and Android Emulator/`adb` are not installed in this build container.
  - Mitigation:
    1. A spec-compliant pure-Kotlin streaming **BLAKE3** engine (`Blake3Hasher`) executes identically on device and in JVM tests, verified against official BLAKE3 test vectors (`""` and `"abc"`).
    2. A ready-to-build Rust `cdylib` crate is provided at `rust/diskprism_core/`. Once NDK + Rust targets are installed, compile with 16 KB page alignment:
       ```bash
       rustup target add aarch64-linux-android x86_64-linux-android
       cargo install cargo-ndk
       RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
         cargo ndk -t arm64-v8a -t x86_64 -o app/src/main/jniLibs build --release
       ```
       Note: `NativeRustBridge` automatically detects and loads `libdiskprism_core.so` when packaged, and falls back gracefully to `Blake3Hasher` otherwise.

## 2. Permission Matrix (Strictly Offline)
| Permission / API | Android Versions | Purpose | Status |
|---|---|---|---|
| `READ_EXTERNAL_STORAGE` | API 30–32 (`maxSdkVersion=32`) | Optional read-only media library scan | Declared, runtime-requested |
| `READ_MEDIA_IMAGES` / `VIDEO` / `AUDIO` | API 33+ | Optional granular media library scan | Declared, runtime-requested |
| `READ_MEDIA_VISUAL_USER_SELECTED` | API 34+ | Partial photo/video access support | Declared, runtime-requested |
| Storage Access Framework (`OpenDocumentTree`, `OpenMultipleDocuments`) | API 30+ | Zero-permission folder/file grants with persistable URI support | Primary default flow |
| `MediaStore.createTrashRequest` | API 30+ | Recoverable user-confirmed Trash & Restore | Implemented |
| `INTERNET` | All | **Explicitly removed via `tools:node="remove"`** | Forbidden & absent |
| `MANAGE_EXTERNAL_STORAGE` | All | Avoided for Play policy & least privilege | Absent |
| `QUERY_ALL_PACKAGES` | All | Avoided | Absent |

## 3. Data & Privacy Architecture
- `android:allowBackup="false"` plus full exclusion rules in `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml`.
- Room database (`diskprism_local.db`) stores resumable file index metadata, protected folders, action history, and a crash-safe `pending_journal` table reconciled on startup without ever replaying destructive requests.
- Zero writes occur during scanning. Remote/virtual cloud documents (`FLAG_VIRTUAL_DOCUMENT` and known cloud authorities) are excluded from offline scans.
- Concurrency starts at 2 bounded readers (`Semaphore(2)`) and automatically throttles to 1 reader when `PowerManager.currentThermalStatus >= THERMAL_STATUS_MODERATE`.

## 4. Untested / Device QA Checklist (Requires Local NDK + Emulator/Device)
- Building `libdiskprism_core.so` with `cargo-ndk`, generating `Cargo.lock`, and verifying 16 KB ELF alignment with `llvm-readelf`.
- Live device/emulator verification across API 30, 33, 34, and 16 KB emulator images (Samsung Galaxy S25 Ultra and 360 dp screenshots).
- Real MediaStore Trash/Restore prompt flow, SD card hot-removal, and multi-gigabyte real-file I/O throughput benchmarks.
- `androidTest` Compose instrumentation execution on hardware/emulator.
