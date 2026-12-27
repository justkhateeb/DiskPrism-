# DiskPrism Mobile · Design and build brief
## Paste this entire brief into Antigravity or Codex

You are the principal Android product designer and engineer for NovarqSoft. Work inside https://github.com/justkhateeb/DiskPrism- (include the trailing hyphen). Build a polished, offline Android storage explorer and deep cleaner. Continue through implementation, tests and a debug APK. Spend ₹0. Keep changes local. No publication, paid APIs, telemetry, advertising or production credentials.

### 01 / Start from evidence

Read repo instructions, Git status, docs, app, Gradle configuration, rust/diskprism_core, JNI bindings and artwork. Identify real, simulated, broken and missing functionality with paths. Run baseline builds and tests. Preserve working code, user edits, package identity and official assets. Keep test fixtures out of production. Do not scaffold another app. Keep Android permissions, UI, streaming and mutations in Kotlin, use Compose for UI and Rust for portable analysis. Prove a native round trip with a known fixture before expanding the bridge.

Write a short implementation checklist in docs and execute it. Start with one complete path from folder selection through real scan, map, duplicate comparison, review, system trash and verified receipt. If blocked on one platform feature, continue independent work. Label untested behavior honestly.

### 02 / Give the app one memorable interaction

The first screen should answer “Where did my space go?” Let the user touch the largest region, see the files responsible, then preview how the map would change after cleaning. Keep the map visible while the question changes. Design the first 20 seconds before building settings.

Use four bottom destinations — Overview, Explore, Clean and History. Settings lives behind a gear. Preserve scroll, zoom, filter, volume and draft selection across tabs and rotation. Back closes the sheet, then exits selection, then zooms out, then navigates. Use a navigation rail and side-by-side detail pane on wide screens.

**Overview at 360 dp width**

- Top row, 56 dp. Official symbol and DiskPrism wordmark at left, settings at right. Below, a volume selector and last successful scan time.
- Lead with free space in 40 sp tabular numerals, total capacity in 16 sp and a slim used/free bar. Make the accessible share explicit. Never infer the size of Android itself from unavailable data.
- Give the interactive map roughly 40% of the usable first screen. Put “Scanned files” and its byte count directly above it. Below it show a labeled legend and one sentence explaining the largest finding. Move secondary content below the fold on compact displays.
- One anchored primary button. Before access, “Choose folders”. After access, “Deep scan”. After results, “Review findings”. While scanning show stage, real progress if known, pause and cancel. Show the previous map with its timestamp until the new snapshot is ready.
- First launch shows actual capacity if available and a simple explanation of access. Never show invented junk counts. One short contextual permission explanation, no onboarding carousel.

### 03 / Build five views over one storage model

1. **Map** — Default squarified treemap. Tile area represents logical bytes. Group by folder, type or age. Use stable ordering, narrow gutters, crisp edges and a minimum label size. Keep small files in an expandable “Other” group. Tap to drill down, long-press to inspect, breadcrumb to return. Show an equivalent sortable list with the same filters. Never enlarge tiny tiles to imply more bytes.
2. **Rings** — Sunburst chart with volume or folder total in the center, first-level folders inside and descendants outside. Tap to focus. Limit depth to three rings and show a detail sheet for narrow arcs. Keep text horizontal.
3. **Growth** — Compare two completed scans. Show diverging bars for additions and removals, ranked by net change. Explain “Videos grew by 3.2 GB. Two recordings account for 2.8 GB.” Generate copy from evidence. Mark scope changes, permission loss and offline volumes separately. Never count them as deletions.
4. **Timeline** — Month-by-month storage heatmap with a year switch, size legend and accessible list. Tap a month to see its biggest files. Use capture dates when reliable, otherwise label modification dates. Include unknown dates. Never equate age with last use.
5. **List** — Search, multiselect, sort by size, name, date or duplicate count. Provide grouped thumbnails, file details and a path to open or share an individual file through explicit user action with temporary read access.

Expose Map, Rings and List in Explore. Put Growth and Timeline in History with deep links from Explore. Keep category colors consistent across screens. Any chart must support TalkBack and keyboard navigation through equivalent controls. Avoid a chart carousel.

**Signature feature — Preview cleanup.** A Before / Preview switch animates selected tiles into outlined empty regions while keeping the original layout stable. Show selected logical bytes, expected immediate effect and potential eventual savings separately. Provide an optional free-space goal such as 5 GB. Rank review opportunities against that goal without selecting anything. If only 2 GB is available, say so. Preview performs zero file writes or deletions.

### 04 / Make deep analysis useful

- Offer Quick scan for metadata, Deep scan for content verification and Custom scan for chosen locations, categories and thresholds. Display scope, skipped items and reasons. Allow pause, resume, cancel and incremental rescan. Treat interrupted snapshots as incomplete.
- Resolve aliases across sources before counting. Distinguish identical content from two references to the same file. When identity is uncertain, exclude the candidate from actionable savings.
- Exact duplicates — group by size, sample to reject mismatches, stream BLAKE3, then compare bytes against a retained copy. Handle non-seekable streams, zero-length files, unknown sizes and changes during reads. Show copies side by side with folder, resolution, date, size and verified status. Let users pin the copy to keep. Block selection of every copy.
- Similar photos — opt-in local perceptual hashing with orientation correction and thumbnail comparisons. Group bursts, resized exports and visually similar shots for manual review only. Add synchronized zoom and a swipe comparison. Explain uncertainty. Never present these as exact matches.
- Videos — rank large recordings, repeated exports and long clips. Show duration, dimensions and bytes per minute when available. Allow local scrubbing without autoplay. Explain why each item surfaced.
- Downloads — old APKs, archives, PDFs, repeated downloads and large transfers. Default to 90 days and 100 MB, both adjustable. Include screenshots, screen recordings and accessible messaging media. Never assume an installer, backup, voice note or archive is disposable. Never unpack archives.
- Local search — support chips and a small deterministic query grammar. Examples include “videos over 500 MB”, “screenshots older than 90 days” and “duplicates in Downloads”. Show how each phrase was parsed as editable chips. Ask for correction on unsupported input. Search can only filter.
- Storage changes — largest new files, fastest-growing folders, recurring downloads and changes since the last cleanup. Offer a rough space forecast only with at least four comparable scans spanning 14 days and stable positive growth. Show assumptions and suppress unreliable estimates.
- Create saved review rules such as “Monthly review of recordings over 1 GB”. Optional reminders open a review screen. No unattended cleanup. Offer folder protection, a hidden-preview mode and local history reset.

### 05 / Visual identity and controls

Use the verified NovarqSoft logo and brand tokens where available. Aim for precise typography, generous whitespace and clear hierarchy. No gradients, glass effects, neon glows, fake gauges, excessive pills or decorative animation. Prefer a continuous canvas with dividers. Reserve elevated surfaces for active controls and sheets.

Implement semantic tokens. These are proposed theme swatches, subject to measured contrast and brand verification.

| Theme | Canvas | Surface | Text | Accent |
|---|---|---|---|---|
| Porcelain | #F7F8FA | #FFFFFF | #15171C | #4338CA |
| Graphite | #15171B | #202329 | #F5F6FA | #B4B9FF |
| OLED | #000000 | #101012 | #FFFFFF | #BBB5FF |
| Forest | #F2F7F4 | #FFFFFF | #122A20 | #006747 |
| Midnight | #081526 | #12243B | #EDF5FF | #8DCAFF |
| Sand | #FAF6EF | #FFFDF9 | #30251B | #884114 |

Add Follow system, live preview and reset. Preserve selection and scroll on theme change. Choose readable foregrounds for filled buttons. Test all states for 4.5:1 normal text and 3:1 large text and meaningful graphics. Use labels, patterns and icons alongside color. Use Inter if licensed assets exist, otherwise system sans. Use 20 dp page margins, 8 dp spacing rhythm, 16 sp body and 14 sp secondary labels. Respect font scaling to 200%.

**Component contract**

- Primary action — 56 dp tall, 16 dp corners, 20 dp icon, 8 dp gap, semibold 16 sp label. One dominant action per screen. Loading holds width and prevents double submission.
- Secondary actions — 48 dp minimum height, subtle outline. Filter chips have readable selected checkmarks. Icon buttons use 24 dp glyphs inside 48 dp targets, with accessible names.
- Selection bar — sticky above system insets. Show count, unique bytes, clear and Review. Never cover the last list row.
- Destructive action — reserve red for final irreversible actions. Use precise verbs such as “Move 8 videos to trash” and “Permanently delete 2 documents”. Provide a clearly visible cancel action. Never rely on gestures alone.
- Motion — press to 0.97 scale in roughly 80 ms, spring back with low overshoot. Map zoom 240–320 ms, sheet transitions 200–260 ms. Keep labels sharp. Use one subtle haptic per deliberate selection when enabled. Respect reduced motion and system feedback settings. No continuous idle animation.

### 06 / Protect the user’s data

Use scoped storage, MediaStore and Android document pickers. Handle partial photo access, revoked grants, removable media and provider differences. Keep remote-only documents out of offline scans. No root, accessibility automation, broad all-files access or private cache claims. Offer Android storage settings for restricted cleanup. Keep thumbnails, history and indexes local, redact logs and exclude sensitive data from backups.

All selections start empty. Show every reason, file and consequence before action. Deduplicate across all categories. Pin protected folders and at least one verified copy in every exact group. Recheck identity, permissions, contents, protected copies and scope immediately before action. Skip anything changed. Prefer system-confirmed MediaStore trash. Keep non-trashable items review-only by default. Only allow permanent removal through a separate explicit per-document flow with supported provider permissions. No recursive folder deletion.

Journal operations and reconcile after interruption without replaying requests. Verify each outcome. Offer restore only where supported. Show moved, failed, skipped and measured free-space change separately. Never claim trashed bytes are immediately free.

### 07 / Build order and proof

1. Baseline audit, design tokens, navigation and real end-to-end path from section 01.
2. Full analysis pipeline, protections, search, goals and preview.
3. Remaining visualizations, history, similar images, themes and accessibility.
4. Performance tuning, failure testing and packaging.

Use bounded streaming, background I/O, batched JNI, cached layouts and thumbnail paging. Never load full videos into memory. Benchmark 100,000 synthetic metadata rows separately from real storage throughput. Measure frame times, peak memory, cancellation latency and cold start. Report actual hardware and data sizes.

**Acceptance fixture** — Three distinct identical 40 MB files plus a second URI for one copy must yield 80 MB potential savings. A different 40 MB file sharing their prefix must remain separate. A 900 MB video tagged as both large and old counts once. Removing access to its folder must never register as 900 MB cleaned. Verify map totals against list totals at every level.

Test offline mode, no grants, partial access, 4 GB+ files, denied trash, changed retained file, SD removal, interrupted cleanup, theme changes during scans, large text, rotation and process recovery. Use disposable test files only. Capture compact Android and Galaxy S25 Ultra-sized screens, including all six theme previews, empty state, map drill-down, comparison, review and receipt. Distinguish emulation from real hardware.

Run Rust formatting, Clippy, tests, Android unit tests, lint, instrumentation and debug assembly where available. Check arm64-v8a and x86_64 native packaging and 16 KB page compatibility. Return the APK path, checksum, installation evidence, screenshot gallery, test results and a feature matrix marked Verified, Implemented but untested, Blocked or Pending. Never claim a working build from screenshots. Do not leave fake buttons, simulated results or silent destructive fallbacks.
