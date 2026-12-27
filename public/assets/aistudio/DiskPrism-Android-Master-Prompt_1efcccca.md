# DiskPrism for Android | NovarqSoft
## Execution prompt for Antigravity or Codex

Act as lead Android engineer, Rust engineer, product designer and QA owner. Design and implement a working offline Android storage analyzer and deep cleaner. Take the project through a tested debug APK. Start with the plan below and continue into implementation. Spend ₹0. No publishing, production changes, accounts, analytics, ads, cloud processing or paid services. Use synthetic test data and disposable emulator files only for destructive tests.

### 1. Inspect and isolate

Inspect local project instructions, Git status, Android SDK, NDK, JDK, Rust targets and available emulators. Look for the Windows DiskPrism source at D:\.gemini\antigravity\scratch\diskprism and official artwork under E:\NOVARQSOFT. Treat both as read-only. Inventory portable Rust modules and Windows dependencies. Create a separate E:\NOVARQSOFT\DiskPrism-Android project or use a new sibling folder if unavailable. Preserve unrelated edits. Use com.novarqsoft.diskprism provisionally. Document missing assets and use a text wordmark until originals are available.

Use Kotlin, Jetpack Compose, Material 3, coroutines, StateFlow and Room. Minimum API 30. Verify current stable target SDK and compatible toolchain, pin versions and include Gradle wrapper and Cargo.lock. Build a Rust cdylib via cargo-ndk and JNI for arm64-v8a and x86_64. Verify 16 KB page compatibility including packaged native libraries. First prove the bridge with a fixture hash on Android. Reuse portable algorithms where justified. Keep Windows APIs, Tauri shell and desktop licensing out of the APK.

### 2. Design the experience

Create light and OLED dark themes using verified NovarqSoft colors, typography and logo. No gradients, flashing warnings, fake health scores or speed claims. Use restrained spring feedback, reduced motion, 48 dp tap targets, TalkBack labels and large text support. Design for one-handed use on Samsung Galaxy S25 Ultra and compact 360 dp screens. Provide screenshots for both sizes.

Use three bottom tabs, Overview, Clean and History. Put settings behind a gear.

- Overview shows free and total space per volume, a segmented usage bar with labeled legend, last scan and one primary action, Deep scan. Distinguish device usage from accessible files. Tap a segment to explore folders by size using a zoomable treemap with a sortable list equivalent.
- Scan shows the chosen scope, files examined, bytes read, current stage, skipped items, pause and cancel. Show indeterminate progress when totals are unknown. Allow results from completed stages.
- Clean ranks findings by potential savings. Each card explains why it appeared. Open a group to compare thumbnails, location, date, size and the copy to keep. Offer protected folders and exclusions. Keep all deletion selections empty initially.
- Review uses a sticky summary with distinct item count and bytes. Separate recoverable trash from permanent actions. Example copy “Move 12 videos to trash? Space may stay occupied until trash is emptied.” Generate actual counts dynamically.
- History shows confirmed actions, failures and available restore options. Handle empty, partial permission, revoked access, low storage, interrupted scan and no matches with actionable messages.

### 3. Build read-only scanning first

Start with the Android system picker for selected files and allowed folders. Use ContentResolver, MediaStore and Storage Access Framework. Persist grants only when supported. Offer optional broader media scans only where permissions and distribution policy allow. Handle Android 11–12, 13 granular permissions and 14+ partial photo access separately. Support removable storage when granted. Exclude remote providers from offline scans unless local availability is verified. Avoid INTERNET, MANAGE_EXTERNAL_STORAGE, accessibility automation, root and broad package visibility. Show exactly what was scanned. Never claim access to other apps’ private caches. Offer a user-operated link to Android storage settings.

Kotlin owns permissions, URI identity, streaming and every mutation. Rust handles grouping, streaming BLAKE3 and ranking. Use reusable bounded buffers, batch JNI calls, handle non-seekable streams, contain panics and close resources on cancellation. Keep scans off the main thread. Start with two readers and reduce under thermal pressure. Persist resumable metadata locally, invalidate stale entries and provide Clear history and index. Exclude sensitive metadata from backups and logs.

### 4. Implement deep cleaning in priority order

1. Exact duplicates. Resolve aliases across providers before counting. Group by known size, filter by sampled bytes where efficient, hash entire candidate streams then compare byte for byte against a retained copy. Never treat matching names, thumbnails or samples as proof. Skip uncertain identities, unreadable files and zero-byte items for duplicate suggestions. Require at least one distinct protected copy. Explain that removing a copy can break a folder reference.
2. Large files and recordings. Default threshold 100 MB, adjustable. Sort by size, preview videos and show duration where available.
3. Old downloads, APK installers, archives, screenshots and accessible messaging media. Default 90 days, adjustable. Treat age and extensions as review signals only. Do not infer that a backup or installer is obsolete. Never extract archives.
4. After the core passes, add optional local similar-photo grouping with perceptual hashes and side-by-side comparison. Keep it separate from exact duplicates. Never auto-select similar images.
5. Clear only DiskPrism’s regenerable cache with explicit consent. No RAM booster, process killer, automatic scheduled deletion or arbitrary scripts.

Count each physical item once across cards. For three distinct identical 40 MB files, display at most 80 MB of potential duplicate savings. A second URI for the same file adds nothing. Keep exploratory categories separate from confirmed reclaimable bytes.

### 5. Add controlled cleanup

Create an immutable review plan. Immediately before acting, recheck grants, identity, size, modification state, protected locations and retained duplicate contents. Skip changes and require fresh review. Use MediaStore.createTrashRequest for eligible media and system confirmation. Verify outcomes per item. Offer restore through the supported system flow when possible. For documents without trash support, default to review only. Enable permanent deletion only for individually selected writable documents with provider support and a separate explicit irreversible confirmation. Never recursively delete directories.

Journal pending operations before launch. Reconcile after cancellation, partial failure or process death without replaying destructive requests. Report bytes moved to trash separately from observed free-space change. Never promise instant recovery or universal undo.

### 6. Prove and package

Run Rust tests, formatting and Clippy, Android unit tests, lint, Compose instrumentation and debug assembly. Test API 30, 33, 34 and latest available Android, including a 16 KB emulator when possible. Cover identical names with different contents, same prefix but different endings, overlapping grants, unknown sizes, files over 4 GB, permission revocation, SD removal, protected originals, mutation during scan, denied system prompt, rotation, process death and restore. Use a fake provider plus disposable real MediaStore fixtures. Verify zero writes during scan, zero duplicate overcount and zero unconfirmed deletions.

Benchmark 100,000 synthetic metadata rows separately from real file throughput. Report device, dataset, peak memory, elapsed time, cancellation latency and UI responsiveness. Target cancellation feedback within one second. Never invent results.

Deliver source, installable debug APK, SHA-256, build and install commands, screenshots, architecture notes, permission matrix, test evidence and remaining blockers. Verify installation and launch before marking device QA passed. If tooling is missing, complete independent work and name exact untested steps. No release keys or store submission. End with a short pass/fail table and artifact paths.

### Engineering references

- https://doc.rust-lang.org/rustc/platform-support/android.html
- https://developer.android.com/about/versions/11/privacy/storage
- https://developer.android.com/reference/android/provider/MediaStore
- https://developer.android.com/guide/practices/page-sizes
