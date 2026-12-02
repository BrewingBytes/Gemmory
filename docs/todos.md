# TODOS

## Monetization

### Gallery banner ad (v1.1)
- **What:** Small AdMob banner on the gallery screen for Free users.
- **Why:** Always-on ad revenue, even from players who never finish a picture.
- **Pros:** Extra ARPDAU at negligible build cost.
- **Cons:** Clutters the most-seen screen. Adds one more ad unit and consent surface.
- **Context:** Deferred at the CEO review on 2026-10-12 (CUT-1 / D2) so testers and store screenshots see a clean gallery. Revisit once production ARPDAU and D7 retention data exist. Remove-ads and VIP must hide it.
- **Effort estimate:** human S / CC S
- **Priority:** P3
- **Depends on / blocked by:** MVP in production with 30 days of ad data.

### Server-side purchase verification
- **What:** A small backend that verifies Play purchases through the Play Developer API (`purchases.subscriptionsv2`, `purchases.products`) and listens to Real-time Developer Notifications (RTDN) for renewals, refunds and revocations. The app trusts the server's entitlement instead of deriving it on the phone.
- **Why:** On-device checks (MVP, eng review E6/D5) can be spoofed on rooted phones, and refunds go unnoticed while the phone is offline.
- **Pros:** Fraud and refund resistance; accurate entitlement across devices; a base for cloud save later.
- **Cons:** First backend for the project (hosting, auth, a privacy policy update). Ongoing ops cost.
- **Context:** Accepted at the CEO and eng reviews on 2026-10-12: on-device only for the MVP, "revisit if refund or fraud signals appear". Start from `shared/policy/Entitlements`, which stays as the pure derivation, with the server becoming its input.
- **Effort estimate:** human M / CC S
- **Priority:** P3
- **Depends on / blocked by:** MVP live; Play Console showing meaningful refund rate or fraud signals.

## CI

### Encoder smoke after Test Lab shuts down
- **What:** Before Firebase Test Lab shuts down on 2027-09-30, take the `v*` tag trigger out of `.github/workflows/testlab.yml` so release-candidate tags don't fail, then run `TimelapseEncoderSmokeTest` and `EncodeCancelTest` by hand on a real phone (`adb shell am instrument -w -e class …`) for each release, and say so in the release PR.
- **Why:** The tag job (#11, D7) and the A06 frame timing (#54) run on Test Lab, which stops working then. The move to Google Cloud's Developer Device Platform (#55) was closed as not planned: it has no free tier and the founder doesn't want a paid device service.
- **Pros:** Tags stay green; the encoder still gets a real-phone check before each release.
- **Cons:** One phone by hand instead of three chip families; the A06 frame-timing line is no longer checked automatically.
- **Context:** #55 closed 2026-10-22 (founder). Setup and quota today: README → "Encoder smoke on Firebase Test Lab" and "Frame timing on Firebase Test Lab".
- **Effort estimate:** human S / CC S
- **Priority:** P2
- **Depends on / blocked by:** Pick it up when a free device-test service appears (then re-open the move in #55's place), or by mid-2027 at the latest.

## Platform

### Cloud save through Play Games Saved Games (round 3, D3)
- **What:** Sync non-photo progress (bundled and remote canvases, unlocks, inventory, the streak) between a player's devices through Play Games Services v2 Saved Games (snapshots), with merge rules that can never duplicate an inventory item or a streak day. Photo canvases never leave the phone.
- **Why:** The category's top complaint is "no cloud sync"; Android Auto Backup already restores the same data on a new phone, but not live between two devices or when backup is off or stale.
- **Pros:** Two-device players keep one progress; a restore that doesn't depend on Google backup.
- **Cons:** Merge rules for a placement log, inventory and streak; Saved Games turned on in the Play Console; privacy policy and Data safety updates; no effect on installs or the first session.
- **Context:** Offered in round 2 (not taken up), raised again by the founder in round 3 ("cloud save could be added through play games? if not then defer") and deferred at the round-3 CEO review on 2026-10-22 (`docs/designs/gemmory-round3.md`). Start from `PlayGamesBackend` and the backed-up stores listed in `BackupRulesTest`.
- **Effort estimate:** human M-L / CC M
- **Priority:** P3
- **Depends on / blocked by:** Store reviews or support asks mentioning a lost save or a second device.

## Localization

### More languages (round 3)
- **What:** Add the next app and store-listing languages after the round-3 set (de, es, pt-BR, fr, it, ro, pl, tr, hu, bg, ja). Candidates: Indonesian, Korean, Vietnamese, Dutch, Czech.
- **Why:** Play search ranks listings per language; each new one opens a market's searches.
- **Pros:** Cheap once strings live in resources (T48) and the round-3 tooling exists (frames, translated titles, glyph test).
- **Cons:** Every monthly picture batch needs titles in one more language; a script our fonts lack needs a bundled font (as bg and ja did).
- **Context:** The founder added languages through the round-3 CEO review on 2026-10-22 and noted "we could add more languages later". Pick by Play Console's per-country store visits and installs.
- **Effort estimate:** human S per language / CC S
- **Priority:** P3
- **Depends on / blocked by:** T48 and T49 shipped; about 30 days of production data per country.

### Languages shipped unreviewed (T49, #136, CEO C10)
Each of these shipped as Claude's draft, with no native-speaker review yet (founder, 2026-10-24: no reviewers lined up). Delete a line once a native speaker has read the app (`composeApp/src/commonMain/composeResources/files/strings/<folder>/strings.xml`, played through once), the listing (`tools/store/listing/<locale>/`) and the drafted live titles (`tools/remote/titles/2026-10-24-live.csv`), and their fixes have shipped. Priority P2: a clumsy line in a stranger's first session costs installs and ratings (CEO O8 accepted the risk).
- **Romanian** (`values-ro`, listing `ro`): the founder reviews it.
- **German** (`values-de`, listing de-DE).
- **Spanish** (`values-es`, listing es-ES and es-419).
- **Brazilian Portuguese** (`values-pt-rBR`, listing pt-BR).
- **French** (`values-fr`, listing fr-FR).
- **Italian** (`values-it`, listing it-IT).
- **Polish** (`values-pl`, listing pl-PL).
- **Turkish** (`values-tr`, listing tr-TR).
- **Hungarian** (`values-hu`, listing hu-HU).
- **Bulgarian** (`values-bg`, listing bg).
- **Japanese** (`values-ja`, listing ja-JP).
- **English listing** (`tools/store/listing/en-US/`): new text drafted with T49 ("a new picture most days" and the feature list must stay true of the build); the founder reviews it before pasting.

### Revisit the bundled Japanese font (round 3)
- **What:** Drop the bundled Zen Kaku Gothic New and let Android draw Japanese in the phone's own Noto CJK font.
- **Why:** The font is most of round 3's install-size growth (about 2.9 MB compressed for every player), while Android already falls back glyph by glyph to the system's Noto fonts, so Japanese never shows empty boxes without it.
- **Pros:** A smaller install for everyone.
- **Cons:** Japanese text no longer matches the bundled design-system fonts exactly (founder's reason for bundling, round-3 CEO C11).
- **Context:** Raised by the round-3 eng outside voice on 2026-10-22 (`docs/designs/gemmory-round3.md`, Eng Review → Outside voice, #1); the founder kept the font and asked for this TODO. GlyphCheck's font list and the design system's typography entry change with it.
- **Effort estimate:** human S / CC S
- **Priority:** P3
- **Depends on / blocked by:** Play Console showing install size hurting installs (store listing to install conversion, or size warnings on low-end phones).

## Game

### Home-screen widget (round 2, E2)
- **What:** A Jetpack Glance widget showing tonight's drop or Today's picture and the current canvas progress; a tap opens that picture's Preview. On-phone state only, never a photo canvas.
- **Why:** A pull that needs no notification permission, for players who decline reminders.
- **Pros:** Reaches the decliners; the art changes with each drop.
- **Cons:** Few casual players add widgets; one more surface to design and keep fresh.
- **Context:** Deferred at the round-2 CEO review on 2026-10-19 (E2, `docs/designs/gemmory-round2.md`), so T35's reminder data comes first.
- **Effort estimate:** human M / CC S
- **Priority:** P3
- **Depends on / blocked by:** T35 live in production; reminder opt-in under 40% of prompts shown.

### "Gems today" / "best session" line on the completion screen
- **What:** A mono line under the completion meta line, such as "2,140 gems today" or "Best session: 1 h 12 min".
- **Why:** One more small win on long canvases, alongside the #35 milestones.
- **Pros:** Cheap to show; motivating for players who come back daily.
- **Cons:** Needs a new per-day counter (no photo data, may be backed up). It crowds the lights-down meta line, and a daily count edges toward a streak mechanic the calm design avoids.
- **Context:** Left out of #35 by the founder on 2026-10-16 (milestones and peek shipped instead).
- **Effort estimate:** human S / CC S
- **Priority:** P3
- **Depends on / blocked by:** closed-test feedback asking for session stats, or D7 retention data showing long canvases are abandoned.

## iOS (from the Stage 0 spike, T59)

### Forced update on iOS
- **What:** the iOS twin of 1.0.10's forced update: read the catalog's minimum for iOS (its own key, CFBundleVersion) and send players to the App Store page with a blocking screen of ours.
- **Why:** iOS copies Android, but iOS has no Play-drawn flow, so it needs a screen in the design system.
- **Context:** pick up before the App Store release (Stage 5); Android's rule is `AppUpdatePolicy` in `:shared`.
- **Priority:** P2

### Canvas numbers at the design's 700 on Android
- **What:** draw the play canvas's numbers (and the streak share card's and widget's) at Atkinson Hyperlegible Mono 700 by setting the variable font's `wght` axis, not `Typeface.create(font, 700)`.
- **Why:** shipped Android draws them at the font's default 200 with a synthetic bold, off the design system (`design-system.md`, Atkinson 700). Founder, 2026-11-06: the shared renderer draws 700.
- **Context:** happens in Stage 1a (T62), when the shared renderer replaces `CanvasRenderer`; the goldens in `goldens/renderer/` are recaptured at 700 then, and the Stage 0 test's weight-200 font goes. The share card and widget follow in their stages.
- **Priority:** P2 (with 1a)

### Japanese phrase breaks on iOS
- **What:** break Japanese titles at phrases on iOS as Android 13+ does (the time-lapse frame's title and the founder clip's promise), for example with a phrase segmenter run in common code that inserts break opportunities before layout.
- **Why:** Compose on iOS has no `LineBreak.WordBreak.Phrase` (it's Android-only API in 1.12.1), so the shared frame breaks Japanese between characters there. `GoldenIosTest` reports how many rows of `goldens/renderer/ja-wrap.txt` differ (eng R10-3).
- **Context:** due before Stage 2's Japanese TestFlight build; re-check on each Compose update first.
- **Priority:** P2 (Stage 2)

### German and Hungarian hyphens in the drawn titles
- **What:** hyphenate the time-lapse frame's German and Hungarian titles at the old frame's frequency again (`StaticLayout`'s `HYPHENATION_FREQUENCY_NORMAL`).
- **Why:** since T62 the shared frame wraps through Compose, whose `Hyphens.Auto` is Android's full frequency; Compose 1.12.1 has no normal one, so a long German or Hungarian title may break with a hyphen where the old frame moved the word down. Accepted by the founder on 2026-11-14 (PR B review); the goldens cover only English and Japanese.
- **Context:** re-check on each Compose update; if it gains a normal frequency, switch to it and add a German frame golden.
- **Priority:** P3

### The founder clip stills on the shared frame
- **What:** move the debug Clips screen's stills (`clips/ClipStills.kt`: its before/after and labelled stills) from androidApp's old `FrameStyle` to composeApp's `render.FrameStyle`.
- **Why:** T62 PR B moved every shipped drawing of the time-lapse frame to the shared one; this debug-only founder tool (T47) still draws the old one, so it blocks deleting the old renderers.
- **Context:** due with the deletion of the old renderers and `SHARED_RENDERER`, after one Android release ships on the shared ones (Stage 1a rule).
- **Priority:** P2 (with the old renderers' deletion)

### Dynamic Type while the app is open
- **What:** observe `UIContentSizeCategory.didChangeNotification` in `iosMain` and re-provide the font scale, since Compose 1.12.1 reads it only at launch.
- **Context:** Stage 1c (T64), with the first shared screens; re-check on each Compose update first.
- **Priority:** P2

### Strings: `%%` and the in-app language
- **What:** Compose Resources 1.12.1 shows `%%` literally and can't take the app's chosen language, so Stage 1b (T63) uses our own XML reader (eng D23's fallback).
- **Context:** `StageZeroChecksTests.testPercentSign` is an expected failure; it fails (and says so) once a release fixes `%%`.
- **Priority:** P1 (with 1b)

### Cross-platform text at small cells
- **What:** numbers from 16dp rasterize differently on iOS and Android (SSIM 0.90-0.96 at 700 against the 0.97 bar). Try matching font hinting and edging on both before Stage 2's gate.
- **Priority:** P2 (before Stage 2)

### ICU data built for iOS 18.5
- **What:** linking warns that skiko's ICU object was built for iOS 18.5 while the app's minimum is 18.0 (eng D2). Decide in Stage 2 whether the minimum moves to 18.5 or the warning is harmless.
- **Priority:** P3

### Renderer batch size on iOS (from the #167 review)
- **What:** iOS `drawCellBatch` passes the whole capacity arrays (up to 16k quads) to `drawVertices` on every batch, zeroing the tail instead of copying. (The other half, the atlas not reusing the evicted bucket's bitmap, was fixed in T62's PR A, #182: `render.CanvasRenderer`'s `Atlas.of(…, recycled)`.)
- **Why:** it costs per-frame marshalling that the 120 Hz gate (draw p95 0.67 ms on the 15 Pro Max) didn't catch.
- **Context:** Stage 1a (T62): measure `copyOf(count)` against the zeroed tail on the phone.
- **Priority:** P2 (with 1a)

### Test hooks and backup exclusion in the iOS app (from the #167 review)
- **What:** (c) `-reset` (deletes the save) and `-bench` work in Release builds, because the UI tests run against Release; gate them before the app ships. (d) Check whether `NSURLIsExcludedFromBackupKey` also keeps files out of iPhone-to-iPhone transfer (AGENTS.md: photo data stays out of backup and device transfer).
- **Context:** Stage 1c (T64), before photo files are stored on iOS. Since T60 the Release build is what an `ios-v*` tag sends to TestFlight; testers can't pass launch arguments, so (c) stays P3 until the App Store release.
- **Priority:** P1 for (d), P3 for (c)

### Linker warnings from Kotlin/Native's caches under Xcode 27
- **What:** linking the iOS test binaries prints `warning: could not open …/klib/cache/ios_simulator_arm64-gSTATIC-system/…-cache.a(….a.o)` for each platform cache (Xcode 27.2, Kotlin 2.4.21). The tests link and pass.
- **Context:** recheck on the next Kotlin update; if it persists, report it to JetBrains or turn off the native cache for the test link.
- **Priority:** P3

### iOS CI hardening (from the #168 review)
- **What:** (a) put the `IOS_*`/`ASC_*` secrets in an `ios-release` GitHub Environment with you as required reviewer, and set `environment: ios-release` on the `testflight` job; (b) pin the actions in `ios.yml`'s `testflight` job (at least `gradle/actions/setup-gradle`) to commit SHAs, with Dependabot keeping them current; (c) post `ios-gate` from the base branch's script (`workflow_run` or `pull_request_target`) so fork PRs get it and a PR can't grade itself.
- **Why:** today anyone with push access can tag a main commit and get it signed, mutable action tags run beside the signing secrets, and a fork PR can't merge (workflow.md → iOS → What the gate can't do).
- **Context:** a second collaborator, an outside contributor's PR, or the first App Store release, whichever comes first.
- **Effort estimate:** human S / CC S
- **Priority:** P3

### 1.0.7 ad spots: low findings left from the pre-landing review (2026-11-27)
- **What:** none loses a reward or breaks a cap rule; each is a rough edge.
  - A retry after "Watch to the end to get it" often gets "No video right now": a slot leaves the cache when shown and reloads only on dismiss (`AdMobGateway.showSlot`). Show the retry only while the slot is ready.
  - A slot whose load fails isn't retried during that visit (`AdMobGateway` `failed`); Today's gift then stays hidden until the gallery is rebuilt. Add a backoff retry while wanted.
  - The intro counts toward the gap and cap even if its video expired or failed between the check and Watch; no fallback to today's interstitial.
  - A gift or "same again" won while the Activity is recreated (rotation mid-video) is paid but its wheel result isn't shown; keep the last granted outcome per spot and show it on the next composition.
  - The gift popup's idle timer can mark the popup shown while a full-screen ad, share sheet or billing sheet is up; and a gallery open past midnight keeps yesterday's gift state until it recomposes.
  - `InventoryState.rewarded` grows by about two ids a day (`gift-<day>`, `gift-popup-<day>`) and never trims; trim day ids older than a week.
  - The consent re-ask can land over a reminder or widget tap's route on a cold start.
  - Analytics: `rewarded_offer_seen` for the intro has no `reward_type`, and `reward_type` (`daily_gift`, `same_again`) differs from `placement` (`daily_chest`, `double_wheel`); explorations group by `placement`.
  - `AdMobGateway`'s slot maps are unsynchronized; every caller is on Main today, worth a `check` on the main thread.
- **Context:** after the first week of 1.0.7 data, or with the next ads change.
- **Priority:** P3
