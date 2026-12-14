# Gemmory: Diamond Painting

An Android diamond-painting game. You turn your own photo into a gem canvas you can finish, then share a 9:16 sparkle time-lapse of it. The game also ships 49 bundled pictures, from a 5-minute starter (The Starry Night) through Quick and Medium up to ~15k-gem Big pictures, and more arrive without an app update (remote pictures, checked once a day). It's free with ads, and a VIP subscription removes them.

It's for adults only. User photos never leave the phone: there is no upload, no backend for user content, and photo data is excluded from cloud backup and device transfer.

## Layout

| Module | What's in it |
|---|---|
| `shared` | Kotlin Multiplatform, pure `commonMain` (no `android.*` or `java.*`; it also builds for iOS): the photo-to-grid converter, game rules, the save and grid codecs, the ad policy and the daily ledger. Build-time tools live in `jvmMain` |
| `androidApp` | Jetpack Compose app: gallery, photo flow (ML Kit face check), play canvas, time-lapse encoder, AdMob + UMP, Play Billing, Firebase Crashlytics/Analytics |
| `composeApp` | Compose Multiplatform UI shared by Android and iOS (iOS plan, eng D1). The shared renderers (T62) and, from T63, the app's resources in `src/commonMain/composeResources/`: the fonts (`font/`), the bundled pictures (`files/pictures/`) and the share images (`files/share/`). Android reads them as assets under `composeResources/com.brewingbytes.gemmory.compose.res/` through androidApp's `SharedResources`; iOS through `Res`. `commonMain` has no `android.*`, `platform.*` or `java.*` (`:composeApp:checkCommonMainPurity`) |
| `iosApp` | The Xcode shell (Swift): shows `:composeApp`'s `GemmoryKit` framework, plus the UI tests (frame gate, play loop, Stage 0 checks) |
| `goldens/renderer` | The renderer golden baseline: the old Android renderers drawn for fixed inputs, read by both platforms' tests (T59, R3-1; full set T62) |
| `tools/bundled` | Source images, review PNGs and `PROVENANCE.md` for every bundled picture |
| `pictures/v1` | The remote pictures' signed catalog and grids, which the app downloads from GitHub (created by the first publish) |
| `tools/remote` | Source images, review PNGs and `PROVENANCE.md` for every remote picture |
| `tools/sounds` | `PROVENANCE.md` for every app sound, which `tools/make_sounds.py` synthesizes into `composeApp/src/commonMain/composeResources/files/sounds/` (shared with iOS since T65), and for the CC0 music tracks (T42; since T63 `.m4a` files in `composeApp/src/commonMain/composeResources/files/music/`, shared with iOS) |
| `docs` | Design doc, design system, issue snapshot, Play compliance, privacy policy, deferred work |

## Docs

| Doc | What's in it |
|---|---|
| [docs/designs/gemmory.md](docs/designs/gemmory.md) | Product design doc: problem, scope, tiers, ad rules, sizes, success criteria, timeline, decision ledgers |
| [docs/designs/gemmory-round2.md](docs/designs/gemmory-round2.md) | Round 2 design doc (T35-T44) and its review ledgers |
| [docs/designs/gemmory-round3.md](docs/designs/gemmory-round3.md) | Round 3 design doc (T45-T52) and its review ledgers |
| [docs/designs/streak-screen.md](docs/designs/streak-screen.md) | Streak screen design doc, its review ledgers and mockup |
| [docs/designs/gemmory-ios.md](docs/designs/gemmory-ios.md) | Gemmory on iOS: staged parity on one shared Compose UI (T59-T68), with the office hours, CEO, eng and design review ledgers |
| [docs/design-system.md](docs/design-system.md) | Design system "The Sorting Tray": tokens, components, navigation, canvas gestures, copy, accessibility |
| [docs/play-compliance.md](docs/play-compliance.md) | Play Console answers, Firebase and API key settings, Test Lab CI credentials, iOS signing and TestFlight secrets, the production gate |
| [docs/reading-first-30-days.md](docs/reading-first-30-days.md) | How to read each success criterion of rounds 1-3 in production: its event or report, the consented-only caveat, the floor of 100 (T46); round 4's T56 buckets and the per-channel readout (T55) |
| [docs/channel-links.md](docs/channel-links.md) | The tagged Play Store link for each place Gemmory is posted (clip bios), the rule for making a new one, the referrer values a channel link never uses, and why clip installs mostly arrive organic (T55) |
| [docs/privacy-policy.md](docs/privacy-policy.md) | The published privacy policy |
| [tools/bundled/PROVENANCE.md](tools/bundled/PROVENANCE.md) | Source, license and freeze settings of every bundled picture |
| [tools/remote/PROVENANCE.md](tools/remote/PROVENANCE.md) | The same for every remote picture, with when it was published |
| [tools/sounds/PROVENANCE.md](tools/sounds/PROVENANCE.md) | Every app sound, made in-house by `tools/make_sounds.py`, and every music track (CC0, with source and author) |

## Build and test

You need JDK 17 and the Android SDK (compile/target SDK 37, min SDK 29).

```sh
./gradlew :shared:allTests                 # converter goldens, game rules, codecs (JVM + Android host)
./gradlew :androidApp:testDebugUnitTest    # app unit tests (Robolectric)
./gradlew :androidApp:assembleDebug :androidApp:lintDebug
./gradlew :androidApp:connectedDebugAndroidTest   # emulator; wrap in `timeout`, a full run takes 3-4 min
```

CI runs `:shared:checkCommonMainPurity :shared:allTests :composeApp:checkCommonMainPurity :composeApp:allTests :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug` on every PR. The check is named `build` and `main` requires it. CI is Linux, so it skips the iOS targets; the iOS tests run on a Mac (docs/agents/workflow.md).

Debug build switches (`-P…`):

- `gemmory.sharedRenderer=false` (T62, iOS Stage 1a) draws the play canvas, the gem pictures, the time-lapse frame (and its before/after picture) and the streak share card with the old Android renderers instead of the shared ones. It applies to every build type: it's the hotfix switch for a release (eng R10-8), and `SharedRendererSwitchTest` fails while it's off, so a hotfix that ships it changes that test in the same commit. The old renderers and the switch are deleted after one release ships on the shared ones.
- `gemmory.fakeBilling` (default `true`) uses a fake Play Billing backend.
- `gemmory.adsOff=true` (#203) runs a debug build the way a release with `gemmory.ads.enabled=false` runs: no ad SDK start, no video offers, every video's reward free. Debug builds and connected tests otherwise keep ads on with Google's test IDs. The release switch is `gemmory.ads.enabled` in `gradle.properties` (off in 1.0.0-1.0.4, on from 1.0.5 after AdMob linked and approved the app; nothing earned while ads were off is taken away).
- `gemmory.firebaseInDebug=true` sends Crashlytics/Analytics from debug builds. By default they only log to Logcat.
- `gemmory.playGames=true` turns Play Games achievements on in a debug build (#49). By default debug builds keep earned achievements in the ledger and hide the Settings row. It needs the debug key's SHA-1 on a Play Games OAuth client and a tester account (Play Games setup below).
- `gemmory.umpDebugEea=true` and `gemmory.umpTestDevice=…` show the EEA consent form; `gemmory.umpDebugUsState=true` shows the US-states one (T34). Logcat `GemmoryAds` then prints the consent result, and `adb shell run-as com.brewingbytes.gemmory cat shared_prefs/com.brewingbytes.gemmory_preferences.xml` shows the GPP string UMP stored.
- `gemmory.fakeReferrer=<utm string>` (T46) makes a fresh install read that string instead of Play's install referrer, e.g. `-Pgemmory.fakeReferrer='utm_source=share&utm_medium=bundled&utm_campaign=timelapse&utm_content=lighthouse'` (quote it for the shell). Logcat `Gemmory` prints `install referrer Referrer(…)` once it's parsed. Only a fresh install reads it (`adb shell pm clear com.brewingbytes.gemmory`). With a picture's id in `utm_content`, the first launch lands on that picture (T50, shared picture landing): a bundled id opens its canvas once the gallery is up, a remote one is offered after the first catalog check.
- `gemmory.firebaseInPerf=true` (T46) makes the `perf` build send to Firebase, for the launch funnel's DebugView check: `./gradlew :androidApp:assemblePerf -Pgemmory.firebaseInPerf=true`, install it on a fresh emulator, `adb shell setprop debug.firebase.analytics.app com.brewingbytes.gemmory`, and watch Firebase console → Analytics → DebugView (or `adb shell setprop log.tag.FA VERBOSE` and logcat `FA`). It keeps Google's test ad IDs. How to read the events afterwards: [docs/reading-first-30-days.md](docs/reading-first-30-days.md).
- `android.testInstrumentationRunnerArguments.deviceChecks=true` runs the `@DeviceCheck` walkthroughs. `@PerfTest` classes (canvas frame timing, gallery load timing) run only on request via `am instrument -e class …`. The canvas frame-timing test fails past its pass line (Frame timing on Firebase Test Lab below).

## iOS (Stage 0 spike, T59)

Gemmory on iOS shares one Compose Multiplatform UI with Android ([docs/designs/gemmory-ios.md](docs/designs/gemmory-ios.md)). Since Stage 2 (T65) the app opens the shared core loop: the gallery, a canvas, its completion, Settings and How to play, routed by `IosApp` on the shared back stack, with no ads or billing yet (Android's ads-off mode). Launched with `-spike` it shows the Stage 0 spike instead: the largest bundled picture (Art Deco Peacock, 106×142) on the play canvas with pinch zoom, pan, tap to place (a wrong color is rejected with no change), save and resume, a timed pan-and-zoom run (**Bench**) and a screen of checks (**Checks**), which the spike's UI tests and the frame gate use. `-reset` starts from a fresh install's canvases. None of it touches the Android release path.

You need a Mac with Apple silicon, Xcode (Xcode 27 for a phone on iOS 27; Xcode 27 needs macOS 26.6+) and an iOS simulator runtime (`xcodebuild -downloadPlatform iOS`).

```sh
./gradlew :shared:iosSimulatorArm64Test        # the shared logic on the iOS simulator
./gradlew :composeApp:iosSimulatorArm64Test    # the bake, and the common renderers against the Android goldens
open iosApp/iosApp.xcodeproj                   # run the iosApp scheme on a simulator or a phone
```

- The Xcode project builds the Kotlin framework itself (its "Compile Kotlin framework" phase runs `:composeApp:embedAndSignAppleFrameworkForXcode`). From the command line: `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -destination 'platform=iOS Simulator,name=iPhone 17 Pro' -derivedDataPath build/ios-dd CODE_SIGN_IDENTITY=- CODE_SIGN_STYLE=Manual DEVELOPMENT_TEAM= build`, and `test` instead of `build` runs the UI tests (`-only-testing:iosAppUITests/SpikeFlowTests`, say). The build is signed ad hoc, as in CI: an unsigned simulator app (`CODE_SIGNING_ALLOWED=NO`) gets no Keychain, so the photo canvases' key (`PhotoCipherTests`) can't be made. New test files in `iosAppUITests/` join the target by themselves (a synchronized folder). Launch switches the UI tests use: `-reset` (no canvases, a fresh install's gallery), `-skip-consent` (the first launch's UMP form counts as answered, as Android's tests seed it; without it a Mac in the EEA gets the form over the gallery), `-photo-fixture` ("New from photo" gets a drawn photo after 8 s in place of PHPicker, which runs outside the app and can't be driven), `-first-run` (the launch counts as a fresh install's first, as Android's `resetFirstRunForTest`: the launch funnel and inventory start over, T56 counts analytics consent as granted, and My Photos gets a one-color 8×6 canvas a test finishes in 48 taps), `-spike` and `-cipher-check`.
- **Firebase on iOS (T65 Stage 2, eng D15):** Crashlytics (with CrashKiOS) and Analytics under UMP consent, from Swift packages pinned in the Xcode project (Firebase iOS, UMP) and driven from `iosApp/iosApp/Telemetry.swift`. Only Release builds on a phone send; simulators never do, and a Debug build only with `-firebase`. Debug-only switches: `-firebase`, `-crash-kotlin` (with `-firebase`: an uncaught Kotlin exception 3 s after launch; relaunch without it, and Crashlytics shows `ForcedKotlinCrash` with its Kotlin file and line once the dSYM is up: `build/ios-dd/SourcePackages/checkouts/firebase-ios-sdk/Crashlytics/upload-symbols -gsp iosApp/iosApp/GoogleService-Info.plist -p ios <the app's .dSYM>`, built with `DEBUG_INFORMATION_FORMAT=dwarf-with-dsym`), `-FIRDebugEnabled` (Analytics DebugView), `-ump-eea` and `-ump-us-state` (UMP's debug geography, as `-Pgemmory.umpDebugEea`). The iOS AdMob app's ID is in Info.plist (`GADApplicationIdentifier`), which UMP needs for its messages.
- The first simulator test run after installing a runtime can hang while the runtime cold-boots; run it again (lessons).
- **CI (T60):** `.github/workflows/ios.yml` runs all of the above on every PR, push to main and merge-queue commit, as parallel jobs (`ios-kotlin` and `ios-iphone`, plus `ios-ipad` in the merge queue and on main, each on its own runner, with `ios` passing when every device does) (Xcode 26.6, iOS 26.5 iPhone 17 Pro and iPad Air 11-inch (M4) simulators) and uploads the `ios-screenshots` artifact from `ScreenshotTests`. Its `ios-gate` status is a required check on main; an `android-hotfix` label lets an Android-only PR merge without waiting for it. `./gradlew -Pgemmory.iosSimulator=<udid> …` pins the Kotlin simulator tests to one simulator, as CI does. Details: [docs/agents/workflow.md](docs/agents/workflow.md) → iOS.
- **TestFlight (T60):** push an `ios-v<marketing>+<build>` tag (e.g. `ios-v0.1.0+1`; `v*` stays Android). The `testflight` job archives with the Apple Distribution certificate, uploads the build and sends the dSYMs to Crashlytics. The version and build come from the tag (the app's `MARKETING_VERSION` and `CURRENT_PROJECT_VERSION`); one-time setup and secrets: [docs/play-compliance.md](docs/play-compliance.md) → iOS signing and TestFlight.
- **Frame gate (eng D12):** `FrameGateTests` launches the spike with `-spike -bench`, which zooms from fit to 48dp cells and back while panning for 10 s, and asserts p95 frame interval ≤ one 120 Hz period and p95 canvas draw ≤ 8.3 ms. On a simulator (60 Hz) it only checks the harness and skips. On the phone: put your team in a local xcconfig outside the repo (`DEVELOPMENT_TEAM = <team id>`, and with a free Personal Team also `PRODUCT_BUNDLE_IDENTIFIER = <your prefix>.gemmory.$(TARGET_NAME:rfc1034identifier)`), then `XCODE_XCCONFIG_FILE=<that file> xcodebuild … -destination 'platform=iOS,id=<udid>' -allowProvisioningUpdates test -only-testing:iosAppUITests/FrameGateTests`. A free team needs 2 of its 3 app slots on the phone and the certificate trusted under Settings → General → VPN & Device Management; the report is attached to the test result and printed (`GemmoryBench …`). For the 60 Hz figure, run it again with Low Power Mode on.
- **Renderer goldens (R3-1, the full set since T62):** `goldens/renderer/` holds the old Android renderers drawn for fixed inputs. `cases.txt` lists them: one bundled picture per crop ratio at the largest size (copied to `pictures/`), each at four zooms × three highlight styles on the empty and half saves, the full save at each zoom, two mystery looks, one effects frame (glint, Find pulse, reveal), `GemRenderer` tiles of every gem color at four cell sizes, and one end card's band and card layers. Since PR B of T62 it also holds the time-lapse frame's layers (`frame-*`: player share, VIP, founder clip and feed cut, English and Japanese, and a Japanese founder clip title cut to 2 lines), the before/after pictures (`beforeafter-*`) and a streak share card per flame tier in English and Japanese (`streak-*`), all listed in the capture's `ArtGoldens`, plus `ja-wrap.txt`: where every Japanese picture title breaks at four widths. To recapture after an intended change to the old renderers, install the debug and androidTest APKs on gemmory_pixel and run `adb shell am instrument -w -e class com.brewingbytes.gemmory.goldens.RendererGoldenCapture -e deviceChecks true com.brewingbytes.gemmory.test/androidx.test.runner.AndroidJUnitRunner`, then `adb pull /sdcard/Android/data/com.brewingbytes.gemmory/files/goldens/renderer goldens/` (Gradle's connected run uninstalls the app and deletes them). `./gradlew :composeApp:connectedAndroidDeviceTest` compares the shared renderers (`SharedRendererGoldenTest`, `EndCardGoldenTest`) with them on Android (geometry and text bars). The frame, before/after and streak goldens need the app's own fonts and words, so androidApp's connected `render.SharedArtGoldenTest` checks them, that Japanese titles still break as `ja-wrap.txt` says (Android 13+), and that the system's Bold text setting leaves them alone (it sets `font_weight_adjustment` through the shell and puts the device's value back). `:composeApp:iosSimulatorArm64Test` compares the iOS drawing of the canvas, gem and end card cases at the cross-platform bar and prints its figures (`GemmoryGolden …` in the test result); it checks `ja-wrap.txt` too, with iOS's phrase breaks (`PhraseBreaks`, T65; two rows accepted, see `GoldenIosTest`). The capture draws each language's art under that language's locale, since Android breaks Japanese at phrases only for Japanese text. The bars and the wrap table's parser live in `composeApp/src/goldenTest/`, shared by both modules' golden tests. Its renders land in `composeApp/build/goldens-ios/`.

## Encoder smoke on Firebase Test Lab

`.github/workflows/testlab.yml` (#11, design doc D7) runs `TimelapseEncoderSmokeTest` and `EncodeCancelTest` on three real phones in Firebase Test Lab, because video encoders differ by chip family. Since T62 the same run per phone also holds the shared renderers' hardware checks (eng D13, D24): `render.HardwareCanvasGoldenTest` draws the play canvas through a Compose `Canvas` on the GPU (one picture at two zooms, empty, half and full) and compares the window capture with the software goldens at SSIM ≥ 0.97 (`GemmoryHardware` in logcat), and the smoke test's `starterByChain` and `quickPhotoCanvasWithIntroByChain` decode the encoded MP4 at the intro (a photo's mid-fade), the build and the end card and compare each frame with the same frame composited in software at SSIM ≥ 0.95 (`GemmoryVideo`). It runs on all three phones when a `v*` tag is pushed (a release candidate, see Release), and by hand: Actions → Test Lab → Run workflow, where "phones" can pick one phone to re-check a single failure with the day's leftover quota.

- **Phones** (one matrix, picked from `gcloud firebase test android models list` on 2026-10-16; chipsets are the makers' public specs, the catalog doesn't list them):

  | Family | Model (`model,version`) | Why |
  |---|---|---|
  | Pixel / Tensor | Pixel 9 (`tokay,35`) | Tensor G4, which uses Samsung's Exynos encoder under Google's build. Newest Pixel with high Test Lab capacity at API 35 (API 36 is medium), so runs don't queue. |
  | Samsung | Galaxy A52s 5G (`a52sxq,34`) | Snapdragon 778G: Qualcomm's encoder, the most common on Android. The Pixel already covers Samsung's Exynos encoder (Tensor G4 logs `c2.exynos.h264.encoder`), so an Exynos Galaxy (the A35 5G of the first run) added nothing. Mid-range with medium Test Lab capacity; the newer A36 5G has only low capacity. |
  | Low-end MediaTek | Galaxy A06 (`a06,35`) | Helio G85, 720×1600 screen, Samsung's cheapest current phone. The other low-end catalog phones are Unisoc (moto g04/g14, TECNO, realme C53) or Snapdragon (A05s). |

- **What passes:** each phone encodes through the app's fallback chain to an MP4 with 1 track, ~16.8 s, 504 frames with the end card (450 for VIP), at 1080×1920 or the 720×1280 fallback, and frames decode at that size; the decoded intro, build and end card frames (and a photo canvas's intro mid-fade) match their software composite at SSIM ≥ 0.95; the play canvas drawn on the GPU matches the software goldens at SSIM ≥ 0.97; 720×1280 is also forced on its own; cancel and delete mid-encode leave no file. A fallback is logged (`smoke fallback:` in the logcat).
- **Results:** the run's summary has the Test Lab console link and a pass/fail row per phone. The `test-lab-results` artifact has each phone's `video.mp4` and `logcat`, and under `artifacts/` the GPU canvas captures (`goldens-hardware/`) and any video frame under the bar, expected and decoded (`goldens-video/`). A failed or inconclusive phone fails the job.
- **Quota:** the project is on the Spark plan: 5 physical-device runs a day at no cost, then Test Lab refuses runs (no bill). Each phone is one run, so one matrix uses 3 and there are no automatic retries. A `v*` tag also runs frame timing on the Galaxy A06 (below), so a release-candidate day uses 4 and leaves 1 for a one-phone re-check. A second run the same day is refused whole (`TEST_QUOTA_EXCEEDED`, the run summary says so); run it again the next day.
- **Catalog:** Run workflow with "Only print the physical-device catalog" ticked lists the phones without using quota; use it when a model above leaves the catalog.
- **Credentials:** Workload Identity Federation, no key file. Setup: [docs/play-compliance.md](docs/play-compliance.md) → "Test Lab CI credentials".
- **Test Lab shuts down on 2027-09-30** (Firebase deprecation notice). There is no move to a paid replacement (#55, closed as not planned on 2026-10-22); what to do before the shutdown is in [docs/todos.md](docs/todos.md) → CI.

## Frame timing on Firebase Test Lab

The same workflow runs `CanvasFrameTimingTest` (#54, design doc → #10 note) on the low-end phone alone, the Galaxy A06 (`a06,35`), as a second matrix: a Big canvas (106×142, 36 colors, a third placed) is panned and pinched across every zoom level with two fingers, and the test fails past the pass line.

- **Pass line:** a frame is missed when it ends more than 1 ms past its own deadline (`FrameMetrics.DEADLINE`, so it holds at any refresh rate; the 1 ms covers the emulator, whose on-time frames end up to 0.6 ms late). Each pan phase may miss at most 5% of its frames, each pinch phase 10% (the first frames at a new zoom bucket build its sprite atlas), the whole run 5%. A phase with fewer than 30 frames fails too. The fit-zoom pan is logged but not checked: the whole canvas shows, so it draws only a few frames. The numbers are constants in the test's companion object.
- **When:** every `v*` tag, after the encoder smoke (it runs even if the smoke failed). By hand: Actions → Test Lab → Run workflow → phones `frames`.
- **Build (#117):** the release-like `perf` build type: R8 and not debuggable like release, signed with the debug key, with Google's test ad IDs, no Firebase, no Play Games and the fake billing backend. The pass line applies to it; the test logs `build perf debuggable=false` first and fails if a perf APK is debuggable. "frame build" `debug` in Run workflow times the debug APK instead, for comparison only. `androidApp/proguard-perf.pro` keeps what the in-process test reaches (AndroidX whole but optimized, Kotlin and coroutines unoptimized, the app classes the test drives) and turns off renaming; `proguard-perf-test.pro` is the test APK's. Build locally with `./gradlew -Pgemmory.testBuildType=perf :androidApp:assemblePerf :androidApp:assemblePerfAndroidTest` (connected tests stay on debug without the switch).
- **Quota:** 1 physical-device run. A tag day uses 4 of the 5 (3 smoke + 1 frames); a by-hand `frames` run fits after a tag run that day, but a full 3-phone re-run doesn't.
- **Results:** the run summary has a "Frame timing on Test Lab" block with the pass/fail row and the per-phase lines (`frames`, p50-max, `missed`) from the A06's logcat; the `test-lab-results` artifact has its video and logcat under `results-frames/`. On the emulator (boot with `-gpu host`), install both perf (or debug) APKs and run `adb shell am instrument -w -e class com.brewingbytes.gemmory.play.CanvasFrameTimingTest com.brewingbytes.gemmory.test/androidx.test.runner.AndroidJUnitRunner`; the lines are under the `CanvasFrameTiming` logcat tag.
- **No Play Games over the canvas (#113):** Test Lab runs with `--no-auto-google-login`, and no build has the Play Games SDK's init provider (T45), so automatic sign-in can't open its overlay on top of the app (the v0.7.0 and v0.8.0 runs failed with "No compose hierarchies found" that way).

## Release

`./gradlew :androidApp:bundleRelease` builds an R8-shrunk AAB. It's signed with the upload key when `local.properties` (git-ignored) sets `gemmory.upload.storeFile`, `gemmory.upload.storePassword`, `gemmory.upload.keyAlias` and `gemmory.upload.keyPassword`. The keystore lives outside the repo, and keystores, passwords and service-account files are never committed. The Play Console answers and the production gate are in [docs/play-compliance.md](docs/play-compliance.md).

Real ads (T34): release builds take the production AdMob IDs from the committed `gradle.properties` (`gemmory.admob.appId`, `gemmory.admob.rewardedUnit`, `gemmory.admob.interstitialUnit`, and from 1.0.7 the ad spots' `bonusUnit`, `giftUnit`, `againUnit` and `rewardedInterstitialUnit`; they aren't secret). `:shared:validateReleaseAdIds` runs first in every release build and fails it when any is missing, blank or Google's test publisher, so a release can't ship test ads or none. Debug builds and connected tests always use Google's test IDs. Unity Ads bids through AdMob mediation with no Unity IDs in the app (they live in the AdMob console). Console setup, test mode and rollback: [docs/play-compliance.md](docs/play-compliance.md) → Real ads.

What the ads earn: `tools/admob/gemmory_ads.py` prints Gemmory's impressions and estimated earnings for today, this week, this month and all time (`--days 14` adds a day-by-day table), from the AdMob API's mediation report (AdMob plus Unity bidding), read-only. Its docstring has the one-time setup: a Desktop OAuth client in `~/.config/gemmory_ads/` and `--login`. The client secret and token stay in that folder, never in the repo.

The app icon (launcher foreground and monochrome, and the 512×512 Play Store icon `tools/store/icon-512.png`) comes from `tools/store/icon.py`; its docstring has the render command.

A release candidate is the `main` commit with the version bump: tag it `v<versionName>` (`git tag v0.3.2 && git push origin v0.3.2`). The tag starts the Test Lab encoder smoke and the frame-timing check (4 of the day's 5 runs); upload the AAB to Play only after both pass.

## Streak widget

The home-screen streak widget (#103) is built with Jetpack Glance (`androidx.glance:glance-appwidget`, in `androidApp/.../widget/`). On the emulator: long-press the home screen → Widgets → Gemmory → Streak. The number is a bitmap in the design-system mono (`numberBitmap`); the line is in the system font. The picker preview is `res/drawable-nodpi/widget_streak_preview.png` on every Android version, a 3x headless-Chrome capture of the tile (Atkinson Hyperlegible Mono number, Roboto line, pulled from the emulator's `/system/fonts`), so redo it when the layout changes. The Glance layout test (`StreakWidgetTest`) is a connected test: Glance's test environment needs Android's `Bundle`.

## Play Games setup

Achievements (#49, no leaderboards) go through Play Games Services v2. The founder does the Play Console part; the app needs only `androidApp/src/main/res/values/games-ids.xml`. While its `game_services_project_id` is blank, Play Games stays off: no SDK start, no Settings row, and what players earn waits in the ledger (`filesDir/achievements/state`) for a build with the ids.

1. **Project.** Play Console → Gemmory → Grow users → Play Games Services → Setup and management → Configuration. Create the Play Games Services project (Gemmory's is project 121638784035, its own Cloud project; Firebase isn't linked and doesn't need to be).
2. **OAuth consent screen** (Cloud Console, only if Play Console asks): External, app name Gemmory, the support email, no extra scopes.
3. **Credentials.** Configuration → Credentials → Add credential → Android, one per signing key, package `com.brewingbytes.gemmory`:
   - the **app signing key** SHA-1 (Protected with Play → Play Store protection → Manage Play app signing): every install from Play. Gemmory's: `60:28:23:2B:95:9E:A8:57:B7:5D:2B:FC:32:C9:F0:13:0E:B9:7F:D1`;
   - the **upload key** SHA-1 (same page): builds signed locally with the upload key. Gemmory's: `97:F7:D0:BA:23:7F:4C:58:03:B3:24:DA:7A:87:AF:B0:61:C7:0B:45`;
   - optionally the **debug key** SHA-1 (`keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`), for `-Pgemmory.playGames=true`.
4. **Achievements.** Setup and management → Achievements → Add (Save as draft), in this order, initial state Revealed. Icons are `tools/achievements/<name>.png` (512×512 PNG, patina table cuts since T40; Play Games greys the revealed one itself and masks the pop-up's icon to a circle, so the art stays in the middle).

   | Name | Description | Incremental (steps) | Points | Icon |
   |---|---|---|---|---|
   | First Sparkle | Finish your first picture. | no | 25 | first_sparkle |
   | Quick Study | Finish a Quick picture. | no | 25 | quick_study |
   | Steady Hands | Finish a Medium picture. | no | 50 | steady_hands |
   | The Long Evening | Finish a Big picture. | no | 100 | the_long_evening |
   | Your Own Gem | Finish a canvas made from one of your photos. | no | 50 | your_own_gem |
   | Show and Tell | Share a finished picture. | no | 25 | show_and_tell |
   | Work in Progress | Share a picture before its last gem. | no | 25 | work_in_progress |
   | Tray Regular | Finish 5 pictures. | yes (5) | 50 | tray_regular |
   | Gallery Wall | Finish 25 pictures. | yes (25) | 150 | gallery_wall |
   | Photo Album | Finish 5 canvases made from your photos. | yes (5) | 100 | photo_album |
   | A Week of Gems | Finish a picture 7 days in a row. | yes (7) | 100 | a_week_of_gems |
   | A Month of Gems | Finish a picture 30 days in a row. | yes (30) | 150 | a_month_of_gems |

   850 of the 2,000 points; the rest stays in reserve. The rules behind each one are `AchievementRules` (`shared/…/policy/Achievements.kt`). To redraw an icon, edit `tools/achievements/icons.html` and run `brave --headless=new --allow-file-access-from-files --hide-scrollbars --window-size=512,512 --virtual-time-budget=2000 --screenshot=$PWD/<name>.png "file://$PWD/icons.html#<key>"` in that folder (keys are in the file's `ICONS`).
5. **Resources.** Achievements → Get resources → Android (XML). Put the export's app id in `game_services_project_id` and each achievement id in the `achievement_*` string of the same name (the names match the export). The ids aren't secret; commit them.
6. **Testers.** Setup and management → Testers → add the closed-test accounts. While Play Games Services is unpublished, only testers can sign in and unlock.
7. **Publish** (Review and publish → Play Games Services) once a closed-test build shows the achievements unlocking. Achievements can be added later. Once published, an achievement can't be deleted, and its initial state and its type (incremental or not) are fixed. Player progress can be reset only on draft achievements.

How it behaves (T45, first run clear): nothing of Play Games before the player's first finish. No build has the SDK's `PlayGamesInitProvider` (the main manifest removes it), and `PlayGamesBackend`, which calls `PlayGamesSdk.initialize`, is created only once the player has finished a picture or earned an achievement (the backed-up `play_games_ready` setting, or the ledger, so an upgrader with either is ready at once). Then it starts at the app's first foreground (founder: as early as allowed); in the session of the first finish itself, at the next gallery visit that isn't that finish's return, with no reminder ask, review flow or rewarded sheet up and no reminder or widget tap opening something over it. A progress share alone (Work in Progress) doesn't make a player ready, since it needs only one gem. Then it signs the player in on its own, with no sign-in screen; when that fails or the player declines, nothing is shown. Until its turn every Play Games call is a no-op, the Settings row is hidden and unlocks wait in the ledger; the first gallery after the start sends them. Unlocks are counted on the phone as they happen and sent only while the Gallery or Settings shows, so Play Games' own "Achievement unlocked" pop-up never covers the canvas or the completion screen. Settings → Achievements opens Play Games' achievements screen (signing in first if needed). A player without a Play Games profile sees Play Games' own "Create a Play Games profile" sheet once, at that first start (never before the first gem; it lands on whatever shows then, as Play Games v2 can't pin its pop-ups). On a google_apis emulator image Play Games can't run (its Google Play services module never downloads); use a Play Store image (`gemmory_play`, lessons) or a phone, with the upload-signed release build and a tester account.

## Making clips (founder clip tool, T47)

Debug builds have a Clips screen for posting time-lapses without finishing a picture by hand: Settings → Clips (the last row before Version; release builds don't have it, and `bundleRelease` fails if the release manifest ever names it). Its picture dropdown (#152) lists every bundled picture and every remote one the catalog check has downloaded and verified, future drops and unearned keepsakes included (only the date and earn gates are bypassed, never the signature). Never a photo canvas.

Pick a picture (type in the menu's search line to filter), an order (By color: palette order, reading order within a color; Ripple: rings out from the center; Random: a shuffle seeded by the picture's id, so it's the same every time), formats (any of 9:16, 4:5, 7 s feed, Stills; all on by default) and languages (any of the twelve, the app's on; "All" for every one), then Add to queue. The queue renders one entry at a time, in order, each through the player's own encoder from a synthetic log, in each of its languages without changing the app's:

| File | What |
|---|---|
| `<id>-<order>-<lang>.mp4` | the 18 s 9:16 time-lapse, 1080×1920 (720×1280 if the phone can't) |
| `<id>-<order>-4x5-<lang>.mp4` | the same at 4:5, 1080×1350 (864×1080 fallback) |
| `<id>-<order>-feed-<lang>.mp4` | the players' 7 s feed cut (T51, design system → Feed cut), 1080×1920: what TikTok, Instagram and YouTube get from a player's share |
| `<id>-before-after-<lang>.png` | 1080×1350: the picture as flat pixel art beside the finished gem canvas, with the title and watermark |
| `<id>-finished.png` | the finished gem canvas alone, about 1080 wide (once: it has no words) |

The videos have their own feed-safe frame (#144, design system → Founder clip frame): the finished picture for 0.5 s, the build with the "Gemmory / Free on Google Play" lockup inside the feeds' safe area, and an end card. `<lang>` is the language's tag (`en`, `de`, `pt-BR`, …): the title, lockup, end card and before/after are in it.

Leaving the screen stops the queue (the file being written is deleted). To pull them:

```sh
./gradlew :androidApp:installDebug
adb pull /sdcard/Android/data/com.brewingbytes.gemmory/files/Movies/clips/ clips/
```

Uninstalling the app deletes the folder. For a remote picture that isn't on the phone yet, open the gallery once online (or run `app.remote.check(force = true)` from a test) so the catalog check downloads it.

## Saved data and the storage seams (T64)

Shared code reaches the phone's data through two seams in `composeApp/src/commonMain/kotlin/com/brewingbytes/gemmory/storage/`:

- `KeyValueStore`: one key-value file of `StorageLayout.Prefs`. On Android, `SharedPrefsStore` wraps the SharedPreferences file of the same name; on iOS (Stage 2) it is an `NSUserDefaults` suite.
- `FileStore`: paths under the files folder, with crash-safe writes (`writeAtomic`: temp file, fsync, rename, folder sync). On Android, `AndroidFileStore` runs today's `AtomicFiles` code over `filesDir`. `FileStateStore` (the policies' small files) is built on it.
- `StorageLayout` names every path and prefs file, and `StorageLayout.neverBackedUp` is the one list of what stays on the phone. Android's backup rules must match it (`BackupRulesTest`), and iOS excludes the same paths.

**Android player data is never migrated, renamed or re-encoded** (eng D7):
- `goldens/storage/prefs.txt` lists every prefs file and key. `PrefsKeysTest` fails on a key the code adds, renames or drops until that list changes on purpose, and a change there is a data migration that needs its own plan.
- `KeyValueSeedTest` (connected) writes every listed key as SharedPreferences' XML, plus a canvas's and the policies' save files, and reads them back value for value through the seams.

## The shared app's services (T64)

Shared screens get their services from one `AppGraph` (`composeApp/src/commonMain/kotlin/com/brewingbytes/gemmory/app/`, eng D6), with no DI library:

- Each shell builds it once from a `PlatformServices`: the key-value files, the `FileStore`, the crash reporter and the clock. On Android, `GemmoryApp` builds it first thing in `onCreate`, and its own `settings` and `dayClock` read through to it. On iOS, `MainViewController(services)` will build it in Stage 2.
- Composables read it from `LocalAppGraph`, which `MainActivity` provides at the root. A composable outside it fails at once, so a test that hosts a screen on its own provides it too.
- A screen's ViewModel is a KMP `androidx.lifecycle.ViewModel` (eng D5), made by `graphViewModel { handle -> MyViewModel(settings, handle) }`. Its services come in through the constructor, never from a `Context`. On Android, `SavedStateHandle` keeps restoring after rotation and process death as before. On iOS it lives in memory.
- A service moves into the graph when the first shared screen needs it. So far: `NonFatalReporter`, `DayClock` and `AppSettings` (on `KeyValueStore`, the same `settings` file and keys).

## Copy and strings (T48)

Every word the app shows is in `composeApp/src/commonMain/composeResources/files/strings/values/strings.xml`, grouped by screen, and in each language's `values-xx/strings.xml` there (T49, below); no user-facing English is written in Kotlin. Since T63 that folder is the one source for both platforms: androidApp adds it as a `res` directory, so `R.string`/`R.plurals` read it unchanged, and iOS reads the same files through `StringsXml` (`shared/copy/`: aapt's escapes, `%1$s`/`%1$d`/`%%`, CLDR plurals in `PluralRules`). Compose resources' own `Res.string` isn't used for the copy: it shows `%%` as it is (Stage 0, #167). To add or change copy:

- Add a `<string>` (or a `<plurals>` where a count shows, with `one` and `other`) in English **and in all eleven languages** (lint's `MissingTranslation` and `MessagesTest` fail on a missing one), and read it with `stringResource(R.string.x)` in a composable, or through `copy/Strings.kt` (`strings()` in Compose, `context.strings` elsewhere) when it takes arguments. Arguments are positional (`%1$s`, `%1$d`) so a translation can reorder them; a percent sign is `%%`.
- Numbers, percents and dates are formatted in the app's language (`app_locale`, each folder's own tag), never the phone's raw locale: pass `strings.number(n)` for a grouped count, and format dates with `strings.locale`.
- `shared/commonMain` builds no English: it returns a message (`ReminderMsg`, `NudgeHint`, `Awaiting`, `ProgressLine`, `MysteryName`, `CanvasSize`), and `copy/Messages.kt` (shared code in `composeApp` since T64) turns it into words with an exhaustive `when`, so a new message without words doesn't compile.
- **Shared code (`composeApp`, T64) reads words by name** through `copy/Words.kt`: `words.text("size_quick")`, `words.plural("nudge_line", n, n)`, `words.number(n)` and `words.weekday(epochDay)`. It is `StringsXml` over the same files, one language over English, with numbers and weekdays from `LocaleFormats` in that language (Android: `java.text`/`java.time`; iOS: `NSNumberFormatter`/`NSDateFormatter`).
  - On Android, `strings.words` gives it for the same language. `AppWords` parses each language once from the APK's assets, since the strings folder also ships as composeResources assets (about 110 KB).
  - On iOS, `IosServices.loadWords` reads the files from the app bundle before the first frame, with iOS's own wording over them (below).
  - No `R` class catches a mistyped name in shared code, so `MessagesTest` resolves every message in every language, and its unused-strings check counts quoted names in `composeApp/src/commonMain`. Lint can't see those uses, so `androidApp/lint.xml` turns off `UnusedResources` for the strings folder only.
- `NoHardcodedCopyTest` (in `testDebugUnitTest`, so CI) fails on a string literal in `src/main/kotlin` or `commonMain` that reads like words; a literal that's never shown goes in its `ALLOWED` list with why. `MessagesTest` checks that every string the code names exists, every string is used, every language has every string with English's arguments, and every `<plurals>` has exactly its language's quantities (`PluralRules`). The copy tests read the real `strings.xml` through `XmlStrings`, so they pin the English word for word. `StringsXmlFilesTest` (`:shared:jvmTest`) checks that `StringsXml` reads and formats every word of every language as Android does.
- **iOS never names another store** (design system → iOS → Store names, F9; App Store Review Guideline 2.3.10). A name in `files/strings-ios/values[-xx]/strings.xml` reads over the shared one on iOS only (`Words.load(tag, Words.IOS_FOLDER)`); aapt never reads that folder. Every string that names Google Play, Play Store, Play Games or Android has its App Store or store-neutral wording there, in English and all eleven languages. `IosStoreNamesTest` resolves every string and plural of every language as iOS does and fails on those names (the translated forms too: "Play Spiele", "Gry Play"…), and checks that each language has every iOS name with the shared string's arguments. A new string that names a store gets its iOS wording in all twelve files.
- iOS's own system-shown words (the name under the icon; the Photos permission text from Stage 2) are in `iosApp/iosApp/InfoPlist.xcstrings`, generated from the same files: add the key to `IosStrings.INFO_PLIST` and run `./gradlew :shared:generateIosStrings` (`IosStringsTest` fails while the file is stale).
- Not translated by us: the debug-only Clips screen and the system's own screens (consent, ads, billing, review, Play Games, the share sheet).

## Languages (T49)

Gemmory ships in English plus de, es (one Spanish), pt-BR, fr, it, ro, pl, tr, hu, bg and ja. Every install carries all of them (language splits off), and on Android 13+ the system lists Gemmory under Settings → Apps → Language; Settings → Language in the app opens that page. Below 13 the app follows the phone.

- **Adding a language:** a `values-xx` folder with every string and its own `app_locale` tag, the tag in `localeFilters` (`androidApp/build.gradle.kts`), in `MessagesTest.TAGS` and `PluralRules`, in `Titles.LANGUAGES` (catalog titles and the batch columns), a listing folder and `StoreFrames.LOCALES`, Google's badge in `composeApp/src/commonMain/composeResources/files/share/play_badge_<language>.png` (pinned in `PlayBadgesTest`), and, for a script Figtree and Bricolage can't draw, faces in `composeResources/font`, `AppFonts` and `GlyphCheck.faces`.
- **Fonts:** `ui/AppFonts.kt` picks the faces by the app's language: Bricolage Grotesque and Figtree for Latin scripts, Geologica and Onest for Bulgarian, Zen Kaku Gothic New for Japanese (licenses in `androidApp/fonts-licenses/`). `GlyphCheckTest` (`:shared:jvmTest`) fails when a string has a character its language's faces can't draw; `FrameTextFitTest` fails when a line the share frame or the streak card draws on one line is too wide in any language.
- **Romanian** is written with ș and ț (comma below) only; `GlyphCheckTest` refuses ş / ţ, and the batch tool normalizes them (`Romanian.normalize`).
- **Bundled picture titles** are `title_<id>` strings (the id with `-` as `_`) in every language; a new bundled picture needs one in each.
- **Translated catalog titles** are an optional `titles` map on a remote picture or collection (`{"de": "…", "pt-BR": "…"}`). Phones before T49 ignore it, so it never raises `minAppVersion`; a phone shows the title of its language, then the language without the region, then English. In a batch, add `title_<lang>` columns to `batch.csv` and `collections.csv` (`title_de`, `title_pt-BR`, …; a blank cell stays English). For pictures and collections already published, write a titles file (`id,title_de,…`, as `tools/remote/titles/2026-10-24-live.csv`) and run `./gradlew :shared:setRemoteTitles -Ptitles=tools/remote/titles/<file>.csv`: it re-signs the catalog with those titles added (other languages kept), then open a PR with `pictures/v1/`. Both tools give a title the English title's checks and warn when a bundled face can't draw it (the phone's font then does).
- **Connected runs in a language:** `StoreScreenshots`, `ScreenSizesWalkthrough` and anything using `TestLanguage` take `-e appLocale <tag>` (Android 13+), and their files gain the tag (`store-de-1-gallery.png`, `walk-ja-…`).

## Store listings (T49)

The listing text for every Play locale is in `tools/store/listing/<locale>/` (`title.txt` ≤ 30, `short.txt` ≤ 80, `full.txt` ≤ 4,000 characters; for the images, `captions.txt` with a title per screenshot, `subtitles.txt` with the line under it, `feature.txt` with the feature graphic's tagline and line and `tablet.txt` with the tablet set's privacy line; `ListingTest` checks the limits, the title rules in `docs/play-compliance.md` and that every line fits its frame). es-ES and es-419 share one text. The images are the photo set: five phone screenshots of photo canvases (the puppy's preview, the cat up close, the puppy part done, the My Photos tab, the finished cat) and a 1024×500 feature graphic. To make a locale's set:

1. On the emulator (Android 13+), capture the raw shots in that language: install the debug and test APKs, push the six photos (`for p in cat sunset cottage sunflowers couple puppy; do adb push tools/bundled/$p.jpg /data/local/tmp/store-photos/; done`), run `adb shell am instrument -w -e class com.brewingbytes.gemmory.app.StoreScreenshots#photoCanvases -e deviceChecks true -e appLocale de com.brewingbytes.gemmory.test/androidx.test.runner.AndroidJUnitRunner` (about a minute; leave out `-e appLocale` for English), then again with `-e storeDisplay tablet` for the tablet shots, then `adb pull` the `store-*.png` from `/data/local/tmp/` into `build/store-shots/`. The canvas titles are in that language too.
2. Frame them: `./gradlew :shared:frameStoreShots -Plocale=de-DE` (leave `-Plocale` out to frame every locale whose shots are there). The 1080×1920 frames and `feature-graphic.png` land in `build/store-frames/<locale>/`: the title and subtitle in the language's faces over the felt, the shot in a phone below. The `tablet-*.png` frames (1920×1080) go to both the 7" and the 10" tablet slots: the text on the left, the shot in a landscape tablet on the right, the first on the puppy's gem art with the privacy line from `tablet.txt`.
3. Upload them with the listing text in the Play Console (Store presence → Main store listing → Manage translations).

## Adding a bundled picture

Grids are frozen once and never re-converted. Re-freezing a shipped picture changes its CRC and orphans saves made on it.

1. Put the source in `tools/bundled/<id>.jpg`. It must be CC0, public domain, or an image-model output with commercial rights (CEO review CONTENT-1). Nothing above PEGI 3 / Everyone, and no identifiable people or brands.
2. Freeze it (`spec` is `quick|medium|big-1:1|3:4|4:3`; `focus` places the crop, 0 = left/top, 1 = right/bottom):
   ```sh
   ./gradlew :shared:freezeBundledGrid -Psource=tools/bundled/<id>.jpg -Pspec=medium-4:3 -Pfocus=0.5 \
     -Pout=composeApp/src/commonMain/composeResources/files/pictures/<id>.gmrg -Preview=tools/bundled/<id>.review.png
   ```
3. Add it to its size group (`QUICK`, `MEDIUM` or `BIG`) in `androidApp/src/main/kotlin/com/brewingbytes/gemmory/bundled/BundledPictures.kt`, with the CRC pinned and its title as `R.string.title_<id>`: add that string to `files/strings/values/strings.xml` and every `values-xx` (T49). The CRC is the grid file's last 4 bytes: `tail -c 4 <file> | xxd -p`.
4. Add a row to `tools/bundled/PROVENANCE.md` (source link, author and date, license or terms URL, spec and focus). `BundledPicturesTest` fails without it.

The gallery shows the starter first, then every Quick picture, then Medium, then Big (`BundledPicturesTest` checks the order).

## Publishing remote pictures

Remote pictures (#43) reach players within a day, with no Play release. The app checks `pictures/v1/` on `main` (`https://raw.githubusercontent.com/BrewingBytes/Gemmory/main/pictures/v1/`) once a day from the gallery, and it refuses anything not signed with the key below. Rules are in the design doc (Locked pictures → Remote pictures).

iOS (T65) checks the same folder through `NSURLSession` (`NsUrlRemoteSource`, with `RemoteFetch.TIMEOUT_MS` as Android). An iOS build number isn't a versionCode, so iOS reads the catalog as `RemoteCatalogs.ALL_FIELDS_APP`, the highest field version this code knows: a picture hand-stamped with a higher `-PminAppVersion` stays hidden on iPhone until the code learns what it needs, and `AllFieldsAppTest` fails on the published catalog to say so. `minAndroidVersionCode` (below) doesn't apply on iOS.

**The signing key** is an Ed25519 key at `~/.gemmory/remote-pictures-ed25519.pem`, with its path in `local.properties` as `remotePictures.signingKey` (or pass `-PsigningKey=`). It never goes in a repo. Keep a copy in a password manager: without it, no catalog can be signed until a release ships a new public key in `RemoteKeys.PRODUCTION`. To rotate it, add the new public key to that list, release, then sign with the new key.

To publish a picture:

1. Put the source in `tools/remote/<id>.jpg`, under the same rules as a bundled picture (CC0, public domain, or an image-model output with commercial rights). The id is new and never reused, and it isn't a bundled picture's id.
2. Run the publishing task. It prints the content check and stops until you pass `-PcontentChecked=yes`: PEGI 3 / Everyone, made for adults, no identifiable people, brands or protected designs, and the license recorded.
   ```sh
   ./gradlew :shared:publishRemotePicture -Pid=<id> -Ptitle="Fox in Snow" -Psource=tools/remote/<id>.jpg \
     -Pspec=big-3:4 -Pfocus=0.5 -Plocked=true \
     -Pprovenance="<source link> | <author, date> | <license or terms URL>" -PcontentChecked=yes
   ```
   The task freezes the grid like `freezeBundledGrid` and writes `pictures/v1/grids/<id>.gmrg`. It adds the catalog entry (CRC, SHA-256, size, colors, `addedAt`, and `minAppVersion`). The task stamps `minAppVersion` with the lowest app that reads the picture right (D14, `RemoteCatalogs.lowestApp`): 11 for a plain picture (the first app with remote pictures), 12 above the Standard colors, 13 for a dated drop. `-PminAppVersion=` can raise it; a lower one is refused. Then it signs `catalog.json` and checks the result with the app's own verifier and the app's public key before writing anything. Last, it writes `tools/remote/<id>.review.png` and appends the provenance row.
   To schedule a drop (T36), add `-PavailableFrom=YYYY-MM-DD`: the picture is downloaded ahead but stays hidden on phones until that local date, when it's New, Today's picture with "New today", and free to start that day only. Its `addedAt` is that date, and it's stamped 13, since an older app would show it at once. One drop opens per date: the task refuses a second picture on a date already taken. Ship an app with drops (0.6.1, versionCode 14; drops need 13 or later) to production before the first dated publish.
   For a richer picture, add `-Pcolors=more` (or `fewer`): it converts at the size's More cap like the photo flow (#29: Quick 24, Medium 40, Big 60, with near-twin shades merged). A picture above the size's Standard count (16 / 24 / 36) is stamped 12: an older app would refuse the whole catalog over it.
3. Look at the review PNG, then commit `pictures/v1/` and `tools/remote/`, and open a PR. Phones pick the picture up within a day of the merge.

### Forcing an update (1.0.10)

From 1.0.10 (versionCode 32) the signed catalog can carry `minAndroidVersionCode`. At its first gallery visit after the consent form, an Android app below it gets Play's full-screen update when Play offers a build at or above it (Play draws every screen). Backing out closes the app, and it asks again at the next launch. A Play error never locks anyone out. Apps before 1.0.10 ignore the field and can't be forced. Without a minimum, Play's dismissible update sheet shows once a week at most, after Play has offered a newer build for 3 days.

1. Release the fix to production first, and wait until Play Console shows it reviewed and live. Forcing toward a build Play doesn't offer yet does nothing.
2. Set the minimum and re-sign the catalog (same signing key as above), then commit `pictures/v1/` and open a PR:
   ```sh
   ./gradlew :shared:setMinAndroidVersion -PminAndroidVersionCode=<versionCode>
   ```
   `-PminAndroidVersionCode=0` clears it. Later publishes, titles and withdraws keep it.
3. Phones pick it up at their next daily catalog check, and are asked at the launch after that. `update_prompted` and `update_declined` (`kind` = `immediate` | `flexible`) count it.

### Ad rules switch (ad-moments)

The signed catalog can carry `"adRules": "classic"`: phones go back to the pop-up ad rules before ad-moments (never in the first session, from the 2nd finish, 10 minutes apart, 4 a day, no ad on leaving a canvas, a skipped intro counts). Absent, or any other value, means the new rules (docs/designs/ad-moments.md). It's the rollback for the 2-week read in docs/reading-first-30-days.md.

```sh
./gradlew :shared:setAdRules -PadRules=classic   # or -PadRules=new to remove it
```

Re-signs the catalog (same signing key as above); commit `pictures/v1/` and open a PR. Later publishes, titles, withdraws and the minimum version keep it. Phones switch at their next daily catalog check (a gallery visit with the check due), and offline phones keep the last verified value.

### Ad placements switch

The 1.1.2 placements (docs/designs/ad-placements.md) each have a kill switch in the signed catalog: `"adsOff"` lists the ones phones must not run.

```sh
./gradlew :shared:setAdsOff -PadsOff=halfway,canvas_open,banner   # any of the three; -PadsOff=none removes the list
```

Re-signs the catalog like `setAdRules`; commit `pictures/v1/` and open a PR. Every other writer keeps the list, and `"adRules": "classic"` turns all three off too.

### Publishing a batch of pictures

A drop every date is about 31 pictures a month (T44, #85), so they're made six at a time and published in one signed batch.

1. **Make the sheets.** Use the prompt in `tools/remote/prompts/sheet-2x3.md`: one ChatGPT image is six pictures in one theme and one aspect. Save each sheet in a new batch folder, `tools/remote/batches/<yyyy-mm>-<letter>/` (e.g. `2026-11-a`). Look at the tiles first: `./gradlew :shared:splitPictureSheet -Psheet=tools/remote/batches/2026-11-a/sheet-1.png -Pratio=1:1` writes them to `shared/build/sheet-tiles/`. A sheet that doesn't split into six tiles of at least 256 px (blank cell, no white gutters, not 3×2 or 2×3) stops with a named error; regenerate it.
2. **Write `batch.csv`** in the batch folder, one row per picture (fields with a comma go in "quotes"):
   ```csv
   sheet,tile,id,title,size,availableFrom,subject,generatedOn,contentChecked
   sheet-1.png,1,autumn-lane,Autumn Lane,medium-1:1,2026-11-01,a country lane under orange trees,2026-10-30,no
   ```
   `tile` is 1-6, left to right then down. `size` names the sheet's aspect, and every row of a sheet has the same one. `subject` is a few words for the provenance row. Optional columns: `colors` (`fewer`, `standard`, `more`), `locked` (`true` by default, since Today's picture only picks locked ones), `focus` (0.5), `prompt` (`prompts/sheet-2x3.md`) and `model` (`ChatGPT image generation (OpenAI)`), and `rewardOf` (T37: a collection id; the row is that collection's keepsake, hidden on phones until the collection is finished, so it has no `availableFrom` and is stamped min app 15), and `mystery` (T43: `yes` on a dated row makes it a mystery picture, its title and art hidden on phones until it's finished; stamped min app 16, so ship an app with versionCode 16 or later (0.8.1) to production before the first one). Optional `title_<lang>` columns carry the translated titles (T49, README → Languages). Leave a bad tile's row out. Dates must be after today, one per date, counting the ones already published.
   For a collection (T37), add `collections.csv` beside it: `id,title,members`, members separated by `;` (e.g. `seaside,Seaside,autumn-lane;harbor;lemons`). Members are published or bundled picture ids, in the order the row shows them; a collection already published with the same id is replaced in place, a new one goes last (the last one is the newest). Collections never raise a picture's min app. Each collection gets at most one keepsake. For a weekly event (T38), add an `event` column (`id,title,members,event`) and put `yes` on its row: its 7 members must be dated drops on 7 consecutive dates, and exactly one picture has `rewardOf` = the event id (its exclusive, earned with 3 finishes in the week). The tool refuses any other shape; a file without the column still reads. Ship an app with collections and events (0.7.0, versionCode 15) to production before the first keepsake or event: an older app skips keepsakes and shows an event's 7 drops as plain drops.
3. **Run it, then do the content check.** `./gradlew :shared:publishPictureBatch -Pbatch=tools/remote/batches/2026-11-a`. While any row's `contentChecked` isn't `yes`, it prints the check (PEGI 3 / Everyone, made for adults, no real people, brands, protected designs or copyrighted characters, provenance recorded), writes each unchecked picture's review PNG to `shared/build/picture-batch/<batch>/`, and stops. Look at each one, set `yes` on its row, and run it again.
4. **Read what it prints.** It splits, freezes and stamps every picture (a dated one gets `addedAt` = `availableFrom` and min app 13), signs one catalog, and checks it with the app's verifier. If anything fails, nothing is written. If everything passes, it writes `pictures/v1/`, each tile as `tools/remote/<id>.jpg` with its review PNG, and one AI-generated provenance row per picture (model, sheet, tile, prompt file, date). Last, it prints how many days of drops are scheduled from tomorrow. Below 14 it warns you to make the next batch.
5. **Open one PR** with `pictures/v1/`, `tools/remote/` and the batch folder (sheets and CSV): catalog, grids and provenance together, or none of them.

The **Drop calendar** workflow (`.github/workflows/calendar.yml`) runs `./gradlew :shared:checkDropCalendar` every day. It verifies the published catalog and fails when fewer than 7 consecutive days of drops are scheduled from today (in UTC+14, where a date opens first). It passes while no picture is dated.

To withdraw a picture, run `./gradlew :shared:withdrawRemotePicture -Pid=<id>`, mark its provenance row withdrawn, and open a PR. The picture leaves every phone that hasn't started it. Never edit `catalog.json` by hand (the signature would no longer match and every phone would refuse it), and never re-freeze a published grid. A fix is a new id.

The catalog carries no switches. It had one, `review` for the in-app review prompt (T39); T52 (review prompt always on) removed it with `:shared:setRemoteFeature`, so the prompt follows its finish rules in every build from 0.8.4 (20) and no flip is needed (`docs/play-compliance.md` → In-app review). An old catalog with a `features` key still verifies: the app ignores the key, and the next publish, withdraw or titles run writes none.

Debug builds can read another catalog folder with `-Pgemmory.remotePicturesUrl=<url ending in />`.
