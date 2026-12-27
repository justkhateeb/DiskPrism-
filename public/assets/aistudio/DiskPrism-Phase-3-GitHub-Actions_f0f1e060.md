# DiskPrism Android · Phase 3
## Build a downloadable review APK and prove it works

Paste this entire brief into the coding agent working in [justkhateeb/DiskPrism-](https://github.com/justkhateeb/DiskPrism-). Keep the trailing hyphen. Execute the work, fix failures and provide evidence. The first deliverable is a downloadable read-only Android APK for visual review on a Samsung Galaxy S25 Ultra.

### 1. Reconcile the repository before changing anything

- Read repository instructions, git status, branch, HEAD, docs/IMPLEMENTATION_CHECKLIST.md, Gradle scripts, manifests, native bridge, test sources, existing workflows and artifact logs. Preserve uncommitted work. Use the existing app.
- The previous report listed 26 passing JVM tests, a 61 MB review APK, a mutation test APK and a compiled instrumentation package. The public artifacts tree showed only instrumentation and logs. Treat these as historical observations. Check tracked paths, ignored files and build outputs. Explain the discrepancy with evidence. Never fabricate a missing binary or assume a previous APK hash applies to a rebuild.
- Identify actual build variants and tasks with Gradle. Check wrapper JAR, executable bit, distribution checksum, JDK, SDK, NDK and dependency requirements on a clean Linux checkout. Repair missing wrapper components using official tooling with verified checksums. Remove dependencies on local Windows paths. Pin compatible versions and document them.
- Keep spend at ₹0. Use included standard Linux runners only after confirming availability within the existing free allowance. No paid runners, external device farms, automatic billing changes or third-party upload sites. No public release, store submission, release signing keys, new credentials, production changes or pushes to main. Follow existing authorization for branch pushes and workflow execution. If remote access is unavailable, finish the code locally and supply a patch and exact activation steps.

### 2. Ship the review build first

Create .github/workflows/android-review.yml with workflow_dispatch and appropriate Android-source push or pull-request triggers. Keep expensive matrices manual. Use contents read permission, pinned reviewed actions, no secrets, no pull_request_target, timeouts and concurrency cancellation for obsolete commits. Do not interpolate untrusted branch or PR text into shell commands.

1. Set up the verified JDK and Android SDK. Run the existing acceptance tests, review-specific unit tests and lint. Report failures and skipped tests separately. Investigate any drop from the historical test count. Fix regressions without weakening assertions.
2. Assemble the actual read-only variant. Preserve the Kotlin fallback so missing native tooling cannot block the first review build. Never silently substitute a standard debug or mutation-enabled APK. If the variant is absent, implement it with application ID com.novarqsoft.diskprism.review and a permanent visible “Read-only review” label.
3. Enforce read-only behavior at the file operation layer. Block deletion, trash, restore, renaming, moving, external writes, write grant requests, background execution and journal replay against user files. Permit private app state and local indexing. Review, selection and preview must remain usable. Verify disabled actions through tests that call the execution layer directly and assert zero provider mutations. Fail packaging on any regression.
4. Inspect the merged manifest and final APK with Android build tools. Verify package ID, minimum SDK 30, no INTERNET permission, backup disabled, debug signature validity and supported ABIs. Explicitly report the active backend. Fail if the output is ambiguous, unsigned or contains the wrong application ID.
5. Stage exactly one installable file named DiskPrism-read-only-review.apk plus SHA256SUMS, BUILD-INFO.txt and INSTALL.md. Include source SHA, workflow run ID, APK byte size, signer certificate fingerprint and tool versions. Generate the checksum from the final signed file and verify it from the staging directory.
6. Upload this allowlisted bundle as DiskPrism-review-<short-sha> with seven-day retention if available and fail on missing files. Exclude all mutation builds, keystores, raw user data and unrelated build directories. Keep test reports separate. Do not commit APKs to Git.
7. In a downstream job download the uploaded bundle, verify its checksum again and install that exact APK on a fresh emulator. Publish the real run URL and artifact URL in the job summary immediately after upload. Clearly distinguish “download available” from “installation passed”. Label download authentication requirements and expiry. Never invent a release URL.

Do not delay the review bundle for the native, screenshot or extended test matrix. If a later check fails, show the failure beside the download and identify the affected scope.

### 3. Capture actual UI evidence

Create a reproducible emulator smoke test using disposable local data. Seed files from a separate fixture helper, including duplicate photos, videos and empty folders. Keep fixtures outside shipping source sets. Verify launch, permission refusal, folder selection, scan, map drill-down, rings, duplicate comparison, cleanup preview, back navigation and restart. Compare seeded file identities and hashes before and after. Fail if any user fixture changes.

- Run one compact 360 dp configuration first. Add an S25 Ultra-like viewport with documented resolution, density and API. Label it as emulated. Never claim physical Samsung testing from a viewport.
- Capture all six themes on the same populated Overview screen. Capture the densest map, narrow ring segments, list, timeline, growth, preview, inaccessible-folder state and 200% font scaling. Do not populate history with invented production data.
- Generate a labeled contact sheet and retain original PNGs. Inspect for clipped values, unreadable labels, system-bar overlap, contrast, misleading tile areas, button feedback and scroll position after returning from detail. Fix observed defects and include before/after evidence. Record a short interaction clip if supported.
- Separate review instrumentation from mutation tests. Check instrumentation target application IDs and signing compatibility. Do not rebuild the review APK under another signing key for the smoke test.

### 4. Isolate destructive testing

Create a manual-only emulator workflow for API 30, 33, 34 and the latest supported image, starting with one API before expanding. Check virtualization support and image availability. Use a fresh disposable emulator, assert the expected emulator serial and fixture ownership, and refuse to run on attached physical devices. Never upload a mutation-enabled app as the review artifact.

Test MediaStore and SAF overlap, revoked access, changed retained copies, cancellation, duplicate taps, process death, trash and restore. Verify restored bytes against pre-test hashes and verify that unselected files remain untouched. Exercise permanent deletion only on dedicated disposable documents. Confirm 80 MB duplicate opportunity for three distinct 40 MB copies plus an alias, and count a 900 MB file in two categories once. Record actual execution counts, sanitized failures and screenshots. A compiled test package alone is not execution evidence.

### 5. Prove native Rust separately

Add a manual native build job. Pin Rust, cargo-ndk and an appropriate Android NDK. Run formatting, Clippy and host tests. Compile arm64-v8a and x86_64, package the shared libraries through Gradle and inspect the final APK. Verify 16 KB ELF segment alignment for every packaged native library and APK zip alignment. Run a native-only JNI test that fails on fallback. Compare known BLAKE3 vectors and streaming fixtures with Kotlin. Record runtime ABI, loaded backend and page size. Mark untested architectures and 16 KB runtime separately. Keep the Kotlin review build available if Rust fails.

### 6. Finish the handoff

Update docs/IMPLEMENTATION_CHECKLIST.md and create docs/PHASE-3-RESULTS.md. Validate workflow syntax, run available checks, and inspect actual CI results when authorized. If a job fails, diagnose the first actionable error, repair it and rerun within budget. Do not enable paid retries. If GitHub execution is blocked, report the exact missing permission or tool and provide the local review APK if built, plus the complete workflow patch.

Return a concise table covering review build, download verification, emulator launch, unchanged files, visual review, destructive test suite, native runtime and physical device QA. Use Passed, Failed, Blocked or Not run. Link evidence for every pass.

End with the actual download link, SHA-256, commit, workflow run and screenshot sheet when available. Include instructions for the owner to sign in to GitHub, open the run, download and extract the review artifact, verify the APK checksum and install only the .review package. Explain any debug signer mismatch without automatically uninstalling apps or clearing data. Public release and personal-file cleanup remain separate decisions.
