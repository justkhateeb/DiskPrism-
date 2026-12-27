# DiskPrism Mobile · Implementation Checklist & Device QA Audit

## Baseline Preservation & Tooling Snapshot
- **Baseline APK preserved**: `artifacts/baseline/app-debug.apk` (61 MB)
- **Baseline SHA-256**: `9baec13c35c8b133c23c488403f29296f1daaa8fe82ec11b624c1d83e5ccd440` (exact match verified before rebuilding)
- **Git status**: Not a Git repository in this container (`.git` absent)
- **JDK**: OpenJDK 21.0.13.1 (Temurin)
- **Android SDK**: `compileSdk 37`, `targetSdk 37`, `minSdk 30`, `build-tools` `36.0.0` & `37.0.0`
- **Missing container tooling**: Android NDK, `rustc`, `cargo`, `cargo-ndk`, `rustup`, Android Emulator/KVM, `readelf`, and official `E:\NOVARQSOFT` brand artwork

## QA Artifacts Produced
| Variant | Path | Size | SHA-256 | Notes |
|---|---|---|---|---|
| Baseline (preserved) | `artifacts/baseline/app-debug.apk` | 61M | `9baec13c35c8b133c23c488403f29296f1daaa8fe82ec11b624c1d83e5ccd440` | Original pre-QA APK untouched |
| **Read-only review APK (Phase 3 staged)** | `artifacts/staging/DiskPrism-read-only-review.apk` | 63,148,888 B | `96cca6aca69c52e1f5f34497c44ec3260148603af48b39c0d6dc5842c176ef50` | `com.novarqsoft.diskprism.review`, launcher label **DiskPrism Review**, `0.1.0-review`, `READ_ONLY_REVIEW=true`, SAF write grants blocked |
| Mutation-enabled test APK | `artifacts/mutation-test/DiskPrism-mutation-test.apk` | 62M | `e99658e774d5d1426c5c783682c4195b9d77bc3e88a23e1413afcd3390e3dbc0` | `com.novarqsoft.diskprism` — **disposable test media only** |
| Instrumentation test APK | `artifacts/instrumentation/DiskPrism-debug-androidTest.apk` | 2,286,522 B | `b8c8dddc2432d58a54ecdca85e857a359cadb147eb0dda4ea8cddff09a36da44` | Includes `DiskPrismReviewSmokeTest`, `DiskPrismFixtureTest`, `DiskPrismNativeOnlyTest` (compiled; host/CI emulator required) |

See `docs/PHASE-3-RESULTS.md` for full Phase 3 reconciliation, GitHub Actions workflows (`.github/workflows/android-{review,destructive-tests,native-rust}.yml`), staging script verification, and owner install steps.

## Verification Logs & Results
- **Unit & Robolectric tests** (`artifacts/logs/unit_tests_qa.log`): **26 tests, 0 failures, 0 errors, 0 skipped**
  - `DiskPrismAcceptanceTest`: 8/8 passed (80 MB + alias, shared prefix, 900 MB single count, revoked folder Growth safety, map/list parity, search grammar, forecast gating, 6-theme WCAG contrast)
  - `DiskPrismEngineUnitTest`: 10/10 passed
  - `DiskPrismQaSafetyTest`: 3/3 passed (read-only executor blocks Trash/Restore/permanent delete & never journals, startup journal reconciliation clears without replay, treemap bounds & proportional area)
  - `DiskPrismUiRobolectricTest`: 2/2 passed (`w412dp-h915dp-xxhdpi`)
  - `DiskPrismLargeFontRobolectricTest`: 1/1 passed (`w360dp-h780dp-xhdpi`, `fontScale = 2.0f`)
  - `ExampleRobolectricTest`: 1/1 passed
  - `ExampleUnitTest`: 1/1 passed
- **Android Lint (`:app:lintDebug`)**: **0 errors, 110 warnings** (top: `UseKtx: 31`, `GradleDependency: 23`, `InlinedApi: 14`, `UnusedResources: 14`)
- **ZIP 16 KB alignment** (`zipalign -c -P 16 -v 4`): **PASSED** on baseline and read-only review APKs
- **ELF `PT_LOAD` alignment** (Python ELF inspection): 4 packaged `.so` files (`libandroidx.graphics.path.so` across `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) all aligned to `0x4000 (16384)`. **No `libdiskprism_core.so` packaged.**

## Fixes Implemented in This QA Pass
- **Read-only review build (`-PreadOnlyReview=true`)**: Added optional Gradle property (no product flavors, `signingConfigs` untouched) setting `applicationIdSuffix = ".review"` and `BuildConfig.READ_ONLY_REVIEW = true`.
- **Execution-layer safety guards (`CleanupExecutor.kt`, `DiskPrismViewModel.kt`, `MainActivity.kt`, `ReviewSheet.kt`, `CleanScreen.kt`, `HistoryScreen.kt`, `SettingsScreen.kt`)**:
  - `CleanupExecutor(readOnlyMode = true)` refuses Trash, Restore, permanent deletes, and journal writes.
  - Added prominent non-flashing `READ-ONLY REVIEW BUILD` banner and disabled action buttons in read-only mode while keeping previews interactive.
  - Added `isActionInFlight` guard against rapid double-taps launching duplicate requests.
  - Strengthened `recheckPlanBeforeAction` to verify retained duplicate copy size and provider-appropriate target `lastModifiedMs` (fixing potential mixed-column query crashes).
- **Visual & accessibility polish**:
  - Fixed `SquarifiedTreemapCanvas` Preview cleanup dashed border to match `6.dp` rounded corners (`drawRoundRect`), removed duplicate solid border, added recursive grandchild selection highlighting, and selected tile ink (`#0A0C10` vs `#FFFFFF`) via `ContrastUtils.contrastRatio`.
  - Fixed 200% font scale clipping risk: `FlowRow` for Overview 40 sp free-space hero and Explore grouping chips; `heightIn(min = 48.dp)` on text buttons across Overview, Explore, Clean, Review, History, and Settings.
  - Added `"Keep"` / `"Review"` micro-labels and TalkBack `contentDescription` semantics on duplicate comparison `RadioButton` / `Checkbox` controls and Explore Preview `Switch`.
- **Instrumentation suite compiled (`app/src/androidTest/java/com/example/`)**:
  - `DiskPrismFixtureTest.kt`: disposable MediaStore fixtures (3×40 MB + alias + matching prefix), BLAKE3 hash parity, 80 MB rule, map/list parity, read-only guard test.
  - `DiskPrismNativeOnlyTest.kt`: fails explicitly when Kotlin fallback runs instead of native Rust `libdiskprism_core.so`; reports ABI and OS page size.
  - Host guide: `docs/HOST_DEVICE_QA.md`.

## Previous-Brief Feature Audit
| Feature | Source Path | Test / Status | Gap |
|---|---|---|---|
| Six semantic themes + Follow system + live preview + reset | `ui/theme/Color.kt`, `Theme.kt`, `SettingsScreen.kt` | **Verified** (WCAG contrast unit test + Robolectric live switch) | Rendered device contact sheet still pending |
| Similar photos (local dHash) | `core/engine/PerceptualHash.kt`, `StorageScanner.kt`, `DiskPrismAnalyzer.kt` | **Implemented** (opt-in, capped at 250 photos/scan, cached in Room) | No real-photo perceptual accuracy device test yet |
| Video comparisons (duration + bytes/min) | `StorageScanner.kt`, `CleanScreen.kt`, `ExploreScreen.kt` | **Implemented** (`DURATION` queried from MediaStore, displayed in cards & inspect sheet) | Side-by-side frame thumbnail comparison not built |
| Protected folders & excluded extensions | `DiskPrismEntities.kt`, `DiskPrismDao.kt`, `CleanupExecutor.kt`, `SettingsScreen.kt` | **Verified** in domain + recheck logic | UI flow test with real SAF folder grant pending |
| Local history & index reset | `DiskPrismRepository.kt`, `SettingsScreen.kt` | **Implemented** (clears Room tables + snapshot prefs) | Not exercised on-device with real Trash receipts |
| Scan resumption / caching | `StorageScanner.kt`, `DiskPrismDao.kt` | **Partial**: Room caches BLAKE3/dHash by `canonicalId+size+mtime` to skip rehashing on re-scan; mid-scan cold-restart cursor resume is **not** yet persisted | Add durable checkpoint queue if multi-hour scans are needed |
| SAF single-file alias overlap | `StorageScanner.kt:670` | **Known gap**: `inspectSingleSafFile` sets `relativeFolder = "Picked files"`, so the same file picked individually + via MediaStore may not alias-match by folder path | Resolve real document path or compare content URI/provider ID |
| Thermal multi-reader concurrency | `StorageScanner.kt:258` | **Safe but serial**: `Semaphore(maxReaders)` checks `THERMAL_STATUS_MODERATE`, but hashing loop runs sequentially (effective concurrency = 1) | Parallelize with `async` only after device thermal profiling |

## Blocked / Pending Host Verification
- **Real device / emulator screenshots & contact sheet (360 dp, S25 Ultra, 6 themes, 200% font scale, TalkBack order, gesture insets)**: **Blocked** (no emulator/KVM in container; run `docs/HOST_DEVICE_QA.md`).
- **Real Trash → verify → restore → hash compare & permanent SAF delete tests (API 30, 33, 34+)**: **Blocked** (no emulator/device).
- **Native Rust `cdylib` (`cargo-ndk`, `arm64-v8a` + `x86_64`, 16 KB emulator test)**: **Blocked** (no NDK/`rustc`/`cargo-ndk` in container; Kotlin BLAKE3 remains active).
- **Official NovarqSoft brand artwork (`E:\NOVARQSOFT`)**: **Blocked** (unavailable in container; geometric mark + wordmark placeholder flagged in Settings).
- **Real device performance telemetry (PSS, gfxinfo frame timing, sustained thermal throttling)**: **Blocked** (only synthetic 100k JVM benchmark available).

## Independent Readiness Verdicts
- **Visual review**: **HOLD (ready for host screenshot review)** — layout, contrast, rounded dashed preview, and 200% font scale fixes pass JVM/Robolectric checks, but real rendered device contact sheets across all 6 themes and S25 Ultra / 360 dp viewports have not been captured yet.
- **Personal-file cleanup**: **NOT READY** — never run on personal files until the mutation-enabled build passes real Trash/Restore hash-preservation, lost-permission, changed-retained-copy, and SAF-overlap tests on API 30/33/34+ emulators and a disposable physical test device.
- **Public release**: **NOT READY** — blocked on real device QA, screenshot sign-off, native Rust `cdylib` 16 KB verification (or formal decision to ship Kotlin-only), official NovarqSoft artwork, and release signing configuration.
