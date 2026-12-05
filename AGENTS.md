# Gemmory

Android diamond-painting game ("Gemmory: Diamond Painting" on Play): turn your own photo into a finishable gem canvas, then share a 9:16 sparkle time-lapse. Kotlin Multiplatform, `:shared` (pure commonMain) + `:androidApp` (Compose); iOS is being built on a shared Compose Multiplatform UI (`:composeApp` + the `iosApp/` Xcode shell, T59-T68). Monetized with AdMob + a VIP subscription.

This file is an index. Details live in `docs/`; read the relevant doc before working in that area. How changes are made, verified and shipped is in [docs/agents/workflow.md](docs/agents/workflow.md); read it before your first change, and add what you learn to [docs/agents/lessons.md](docs/agents/lessons.md).

## Rules that always apply

- **Adults only.** The app is not directed at children (Play Families / AdMob child-directed rules stay off).
- **User photos never leave the phone.** No upload, no backend for user content, and photo data is excluded from cloud backup and device transfer.
- **No ads during play.** A pop-up ad only after leaving the completion screen, and only the opt-in video sheet after leaving a half-done canvas with Back (a break, never mid-play), under the caps in [docs/designs/ad-moments.md](docs/designs/ad-moments.md); nothing ad-related loads while a canvas is open.
- **`shared/src/commonMain` is pure Kotlin.** No `android.*` or `java.*` imports (it also builds for iOS). `composeApp/src/commonMain` has no `android.*`, `platform.*` or `java.*` either.
- **A wrong-color tap is rejected with no state change.** The save log is an ordered list of placed cell indices.
- **UI follows `docs/design-system.md`.** Ask the user before departing from it. When reviewing or QA-ing UI, flag code that doesn't match it.
- **Every PR shows what it changes.** Its body carries emulator screenshots of each screen or state it adds or changes, before and after where something existed (how in [docs/agents/workflow.md](docs/agents/workflow.md)). When the change has no screen of ours (a system or Play sheet, a background job), say so in the body and show the nearest thing that can be captured.
- **Every long-running command has a hard time limit.** Wrap emulator and device work in `timeout` and never wait on one without a bound (details in [docs/agents/workflow.md](docs/agents/workflow.md)).

## Docs index

| Doc | What's in it |
|---|---|
| [README.md](README.md) | What the app is, module layout, a docs index, build/test/release commands, debug `-P` switches, making clips with the debug Clips screen (T47), the iOS spike (T59: building iosApp, the frame gate on a phone, recapturing the renderer goldens), iOS CI and TestFlight tags (T60), saved data and the storage seams with the never-migrate rule (T64), where the copy lives and how to add a string (T48), the eleven languages, fonts, translated titles and store listing frames (T49), how to add a bundled picture and how to publish a remote one (#43), the catalog's ad rules switch (`setAdRules`, ad-moments), a dated batch from ChatGPT sheets (#85), and why the catalog has no switches since T52 (review prompt always on) |
| [docs/designs/gemmory.md](docs/designs/gemmory.md) | Product design doc: problem, scope, tiers, ad rules, sizes, success criteria, timeline, plus the CEO and eng review decision ledgers (E1-E7, D1-D20) |
| [docs/designs/ad-mediation.md](docs/designs/ad-mediation.md) | Real ads design (T34, #74): production AdMob IDs from committed build config, Unity Ads via AdMob mediation bidding, Unity and US-states consent, app-ads.txt, closed-test vs production-launch criteria |
| [docs/designs/ad-moments.md](docs/designs/ad-moments.md) | Ad moments (2026-12-05): pop-up ad after the first finish, the opt-in intro only on Back from a half-done canvas, 3 min apart with no daily cap, `canvas_left` and `interstitial_blocked`, the catalog's `adRules: classic` rollback, the C4 2-week read, with the CEO (C1-C6), eng (E1-E12) and review (R1) ledgers |
| [docs/design-system.md](docs/design-system.md) | Design system "The Sorting Tray": tokens, fonts, components, navigation map, canvas zoom/gesture/haptics rules, copy for every state, accessibility (TalkBack, font scale, reduced motion, large screens), and the iOS section (T61: iOS copies Android; per-screen back, centered sheets from 600 wide, encode/share/photo/Paywall/ATT/Game Center states, haptics and audio mappings, VoiceOver) (`DESIGN.md` at the root is a symlink to it) |
| [docs/designs/gemmory-round2.md](docs/designs/gemmory-round2.md) | Round 2 design doc (T35-T44: evening reminder, scheduled drops, collections, weekly event, review prompt, gems, sounds, music, mystery picture, picture pipeline) with the CEO, eng, design consultation and design review ledgers |
| [docs/designs/gemmory-round3.md](docs/designs/gemmory-round3.md) | Round 3 design doc "strangers in the door" (T45-T52: first run clear, launch funnel, founder clip tool, strings to resources, 11 languages, shared picture landing, feed-tuned share, review prompt always on) with the CEO, eng, design consultation (bg/ja fonts) and design review ledgers |
| [docs/designs/gemmory-ios.md](docs/designs/gemmory-ios.md) | Gemmory on iOS (T59-T68): staged parity on one shared Compose UI, Stage 0 spike → 1a renderers → 1b resources → 1c screens → 2-5 iOS, with the office hours, CEO, eng (E-R*) and design review ledgers; the Stage 0 results are on #167 |
| [docs/designs/streak-screen.md](docs/designs/streak-screen.md) | Duolingo-style streak design doc (celebration, streak screen and calendar, nudge, repair, freezes, widget, share card) with the CEO, eng and design review ledgers, the approved spec tables and the mockup (`docs/designs/mockups/streak-screen/`) |
| [docs/issues.md](docs/issues.md) | Snapshot of every task, T1-T68, with the task-to-issue mapping at its top (round 2: T*n* = #(*n*+41); round 3: T*n* = #(*n*+87); iOS: T*n* = #(*n*+108)) |
| [docs/play-compliance.md](docs/play-compliance.md) | Play Console answers (Data safety, content rating, target audience, ads), Firebase and API key settings, the Test Lab CI credentials (#11), the App Store section (T61: honest age rating, no Kids category, App Privacy labels, privacy manifest, photos encrypted to the device), iOS signing and TestFlight secrets with their rotation (T60), and how the production gate (D18) is checked; [docs/privacy-policy.md](docs/privacy-policy.md) is the published policy |
| [docs/reading-first-30-days.md](docs/reading-first-30-days.md) | How to read every success criterion of rounds 1-3 in production: the event or Play Console report behind each, the consented-only caveat, the floor of 100 players, localized markets pooled, the custom definitions to register (T46); round 4's T56 buckets and the per-channel readout, a saved "T55 channels" exploration (T55); the iOS platform split and after-launch bars (T61, eng D18/D26) |
| [docs/channel-links.md](docs/channel-links.md) | One tagged Play Store link per channel (clip bios now, communities by the naming rule), the reserved referrer values (`utm_source=share`, `utm_content`, `utm_medium`), the clip caveat (T55); the iOS App Store campaign links (`ct`, from Stage 5, T61) |
| [docs/marketing/](docs/marketing/) | Marketing notes: the paid-ads plan on 20 RON a day (`marketing.md`: what Gemmory-1 bought, revenue by country, the Tier A campaign draft, week-by-week decisions), ad ideas and the round-1 ad production plan, the growth plan for the store page and creators (`growth-store-and-creators.md`), the Play promotional event copy in 13 languages (`promo/advent-calendar.md`), the three event images (`promo/`), and the 8 CC0 ad photos with their sources (`photos/SOURCES.md`); the ad videos stay in the local `gemmory-ads` Remotion project |
| [docs/todos.md](docs/todos.md) | Deferred work with the conditions for picking it up (`TODOS.md` at the root is a symlink to it) |
| [docs/agents/workflow.md](docs/agents/workflow.md) | Branches, commits and stacked PRs, the verification commands, the Test Lab quota rule, emulator and device rules, and iOS CI (T60: the required `ios-gate` status, the `android-hotfix` label, simulator screenshots for PR bodies, `ios-v*` TestFlight tags) |
| [docs/agents/lessons.md](docs/agents/lessons.md) | Dated gotchas learned in earlier changes (emulator, connected tests, bundled-picture sourcing) |
| [docs/agents/skill-routing.md](docs/agents/skill-routing.md) | Which gstack skill to use for which kind of request |
| [tools/bundled/PROVENANCE.md](tools/bundled/PROVENANCE.md) | Source, license and freeze settings of every bundled picture |
| [tools/remote/PROVENANCE.md](tools/remote/PROVENANCE.md) | The same for every remote picture (#43), published to `pictures/v1/` with `:shared:publishRemotePicture` (README) |
| [tools/sounds/PROVENANCE.md](tools/sounds/PROVENANCE.md) | Every app sound (T41, #82): made in-house by `tools/make_sounds.py`, no third-party audio; and the six CC0 music tracks (T42, #83) with source, author and conversion |

## Skill routing

When a request matches an available skill, invoke it. The routing table is in [docs/agents/skill-routing.md](docs/agents/skill-routing.md).
