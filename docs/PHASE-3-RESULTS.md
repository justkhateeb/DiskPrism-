# DiskPrism Android · Phase 3 Results

## 1. Repository Reconciliation & Discrepancy Explanation
- **Git state**: Not a Git repository inside this cloud container (`.git` absent), so no commit SHA, remote push, or GitHub Actions run occurred here. Remote workflow execution requires syncing these files to `justkhateeb/DiskPrism-`.
- **Historical vs. current artifacts**: All four APKs (`artifacts/baseline/app-debug.apk`, `artifacts/review/DiskPrism-read-only-review.apk`, `artifacts/mutation-test/DiskPrism-mutation-test.apk`, `artifacts/instrumentation/DiskPrism-debug-androidTest.apk`) exist on disk in this AI Studio container. Large binary APKs must **never** be committed to Git (`.gitignore` now explicitly excludes `*.apk`, `*.aab`, `*.jks`, `debug.keystore.base64`, `artifacts/baseline/`, `artifacts/review/`, `artifacts/mutation-test/`, `artifacts/instrumentation/`, and `artifacts/staging/`), which explains why a public GitHub tree should not rely on committed APK binaries—only GitHub Actions uploaded artifacts.
- **Clean Linux checkout fix**: `debug.keystore` is gitignored. All three workflows generate an ephemeral `debug.keystore` via `keytool` when absent (no secrets required, nothing committed).
- **Gradle wrapper**: `gradlew` is executable (`-rwxr-xr-x`, 8618 B), `gradle/wrapper/gradle-wrapper.jar` present (46175 B, SHA-256 `b3a875ddc1f044746e1b1a55f645584505f4a10438c1afea9f15e92a7c42ec13`), distribution pinned to `gradle-9.3.1-bin.zip` with `validateDistributionUrl=true`.
- **Windows paths**: Zero Windows paths exist in Kotlin/Gradle sources (only historical notes in `docs/`).

## 2. Phase 3 Status Table
| Gate | Status | Evidence / Blocker |
|---|---|---|
| Review build (`-PreadOnlyReview=true`) | **Passed** (local) | `artifacts/staging/DiskPrism-read-only-review.apk` (63,148,888 bytes, `com.novarqsoft.diskprism.review`, label **DiskPrism Review**, `0.1.0-review`, Kotlin BLAKE3 fallback). `artifacts/logs/phase3_review_gradle.log` |
| Unit, acceptance, Robolectric & lint | **Passed** (local) | 26 tests, 0 failures, 0 errors, 0 skipped; Lint: 0 errors, 110 warnings. |
| Read-only execution & write-grant guard | **Passed** (unit + code audit) | `CleanupExecutor(readOnlyMode=true)` blocks Trash/Restore/permanent delete/journal; `onSafFolderPicked` requests read-only grant in review mode; zero `openOutputStream`/`renameDocument`/`moveDocument`/`WorkManager` references in `app/src/main`. |
| Manifest, signer, zipalign & ELF 16 KB check | **Passed** (local) | `scripts/verify_and_stage_review_apk.sh` verified `minSdk=30`, `targetSdk=37`, no `INTERNET`, `allowBackup=false`, V2 signer SHA-256 `aeeb48b89ed50ec7816121d7af39317d8901e8a9e1e821bd63bcc5962354e6c8`, `zipalign -c -P 16 4`, and `0x4000` `PT_LOAD` on all 4 packaged `libandroidx.graphics.path.so` ABIs. |
| Download verification (GitHub Actions upload/download) | **Blocked** | Workflows created and validated locally (`bash -n`, 40-char SHA-pinned action audit), but this container has no Git remote/token to push or trigger GitHub Actions. |
| Emulator launch & unchanged files | **Not run** | No KVM/emulator in container. `DiskPrismReviewSmokeTest.kt`, `scripts/seed_disposable_fixtures.sh`, and downstream CI emulator job are ready for GitHub Actions / local host. |
| Visual review (6 themes, 360 dp, S25 Ultra emulated, 200% font, contact sheet) | **Blocked** | Needs emulator/device screenshot capture. |
| Destructive test suite (API 30/33/34/35) | **Not run** | Manual workflow `.github/workflows/android-destructive-tests.yml` created; test package compiled (`artifacts/instrumentation/DiskPrism-debug-androidTest.apk`), execution requires disposable emulator. |
| Native Rust runtime (`arm64-v8a` / `x86_64`, 16 KB) | **Blocked** | Manual workflow `.github/workflows/android-native-rust.yml` created; no NDK/`rustc`/`cargo-ndk` in container. Kotlin BLAKE3 remains active. |
| Physical Samsung Galaxy S25 Ultra QA | **Not run** | Requires owner download & sideload of the `.review` APK after CI run (or directly from local staging bundle). |

## 3. Staged Local Review Bundle (`artifacts/staging/`)
Exactly four allowlisted files verified via `scripts/verify_and_stage_review_apk.sh`:
- `DiskPrism-read-only-review.apk` — `63,148,888` bytes — SHA-256: `96cca6aca69c52e1f5f34497c44ec3260148603af48b39c0d6dc5842c176ef50`
- `SHA256SUMS` — `sha256sum -c SHA256SUMS` returned `OK`
- `BUILD-INFO.txt` — package, label, SDKs, active backend, signer fingerprint, tool versions
- `INSTALL.md` — checksum and `.review`-only install instructions

## 4. Workflows Created (All 40-char SHA Pinned, `contents: read`, Zero Secrets)
1. `.github/workflows/android-review.yml` — builds read-only review APK, checks unit test count ≥ 26 & lint, verifies manifest/signer/zipalign/ELF, stages the 4-file allowlisted bundle, uploads `DiskPrism-review-<short-sha>` (7-day retention), and runs a downstream download + checksum re-verify + optional KVM emulator smoke job.
2. `.github/workflows/android-destructive-tests.yml` — manual-only (`workflow_dispatch`) disposable emulator matrix (`30`, `33`, `34`, `35`); refuses physical devices; never uploads mutation APKs as the review artifact.
3. `.github/workflows/android-native-rust.yml` — manual-only (`workflow_dispatch`) pinned Rust `1.85.0` + `cargo-ndk 3.5.4` + NDK `28.0.13004108`; runs `fmt`, `clippy`, `cargo test`, builds `arm64-v8a` & `x86_64` with 16 KB `max-page-size`, and checks ELF + zip alignment.

## 5. Activation & Owner Install Instructions (GitHub Actions)
1. Push this workspace to a **non-`main` branch** of `justkhateeb/DiskPrism-` using the AI Studio GitHub panel or local Git client.
2. Sign in to GitHub, open **Actions → Android Review Build**, confirm the run succeeded, and download **`DiskPrism-review-<short-sha>`** (sign-in required; 7-day retention).
3. Extract the zip and verify before installing:
   - Linux/macOS: `sha256sum -c SHA256SUMS`
   - Windows PowerShell: `Get-FileHash .\DiskPrism-read-only-review.apk -Algorithm SHA256`
4. Install **only** `DiskPrism-read-only-review.apk` (`com.novarqsoft.diskprism.review`, label **DiskPrism Review**).
5. **Debug signer mismatch**: If an older `.review` build was installed with a different debug keystore, Android shows `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Do **not** clear personal data or uninstall unrelated apps—only uninstall `com.novarqsoft.diskprism.review` manually if you intend to replace it.
6. Public release and personal-file cleanup remain separate decisions.
