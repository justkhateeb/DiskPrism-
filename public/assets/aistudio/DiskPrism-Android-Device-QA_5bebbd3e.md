# DiskPrism Android • Device QA and visual polish
## Execution prompt for the existing build workspace

Continue in justkhateeb/DiskPrism- where the previous build ran. Read docs/IMPLEMENTATION_CHECKLIST.md and inspect Git status. Preserve working code and unrelated changes. Execute fixes and tests now. ₹0 spend, no publishing or external uploads. Use only disposable test media on an isolated emulator or dedicated test profile. No deletion tests on personal files.

### 1. Preserve the baseline

Before rebuilding, copy the existing app/build/outputs/apk/debug/app-debug.apk to a separate artifacts/baseline directory. Check SHA-256 against 9baec13c35c8b133c23c488403f29296f1daaa8fe82ec11b624c1d83e5ccd440. Document any difference without overwriting the original. Record commit, dirty state, tool versions and APK contents. Rerun :app:testDebugUnitTest, lintDebug and assembleDebug. Record actual test counts, failures and skips.

### 2. Prove real file handling first

Build a separate read-only review APK with mutations disabled at the execution layer, including restored intents, workers and journal replay. Keep normal preview interactions usable. Use a separate application ID suffix. Include a prominent read-only indicator. Verify the filesystem remains unchanged after scan and preview.

Create an instrumented fixture installer or helper app that owns disposable shared media independently of DiskPrism. Include three identical 40 MB files, an alias, a different file with matching prefix, and a video in multiple categories. Verify 80 MB duplicate opportunity, no alias double count and map/list parity. Test denied, partial, granted and revoked access, SAF and MediaStore overlap, process restart and stale URIs on API 30, 33, 34 and newest available. Record unsupported cases.

On the isolated test build exercise review → cancel → retry → system trash → verify → restore. Compare content hashes before and after. Test lost permission, changed retained copy, interruption during confirmation, repeated taps and partial success. Never replay pending deletes. Confirm no unselected file changed. Count trash separately from actual free space. Keep permanent deletion disabled in the review build. Test it separately only on disposable SAF documents with explicit confirmation. Treat any wrong-file action or unexplained disappearance as a release blocker.

### 3. Inspect what the user actually sees

Capture and inspect real rendered screens at 360 dp and S25 Ultra-like dimensions. Label emulator and physical device results separately. Make a contact sheet with identical data across all six themes. Include first launch, partial access, active scan, dense map, rings, timeline, duplicate comparison, Before/Preview, receipt and empty history. Check 200% font scale, gesture insets, TalkBack order, 48 dp hit areas, dark mode and reduced motion.

Ask whether a first-time user can identify the largest category, drill into it, compare two copies and return without losing context. Fix overlapping labels, misleading tile area, hidden controls, tiny targets, unclear scope, clipped numerals and ambiguous delete wording. Keep Before and Preview geometry stable. Capture before/after evidence. Use official NovarqSoft artwork only if available. Flag placeholders.

### 4. Verify Rust independently

Provision compatible pinned NDK, Rust targets and cargo-ndk where available. Build arm64-v8a and x86_64. Inspect every packaged native library for ELF alignment and check APK zip alignment for 16 KB pages. Run on a verified 16 KB emulator where possible. Add an instrumented native-only test that fails if fallback runs. Compare Rust and Kotlin BLAKE3 against known vectors and streamed fixtures. Record backend, ABI, device page size and timings. Keep Kotlin usable if native tools remain unavailable. Never mark fallback execution as Rust verified.

### 5. Close gaps and deliver

Check the previous brief for unreported features, especially similar photos, video comparisons, protected folders, local history reset and scan resumption. Mark each with source path, test or remaining gap. Measure peak memory, frame timing, scan duration, cancellation and sustained thermal behavior where possible. Separate synthetic benchmarks from real device results.

If virtualization is unavailable, still write the instrumentation suite, compile its test APK, provide exact host commands and complete all independent checks. Do not silently substitute JVM results for device evidence.

Update docs/IMPLEMENTATION_CHECKLIST.md. Return the actual read-only APK as a downloadable artifact, SHA-256, size, build variant, screenshot sheet, test logs and remaining blockers. Keep the mutation-enabled test build separate and clearly labeled. Report independent readiness verdicts for visual review, personal-file cleanup and public release.
