# Play compliance and the production gate

What Gemmory declares in Play Console, Firebase and Google Cloud (and, for iOS, in App Store Connect: App Store below), why, and how the founder decides when production can open (#5 T5, design doc D10, D17, D18). The founder enters every Console answer by hand. Keep this file in step with the app: when an SDK, an event, a permission or a backup rule changes, update the matching row here, then [privacy-policy.md](privacy-policy.md), then the Console.

Facts the answers rest on (checked 2026-10-15 on 0.2.4 (6), Firebase BOM 34.19.0, Google Mobile Ads 25.5.0, UMP 4.0.0, ML Kit face detection 16.1.7, Play Billing 9.1.0, targetSdk 37; Play Games Services v2 22.1.0 added 2026-10-18, #49):

- Photos are processed only on the phone. Nothing in the app uploads them (AGENTS.md).
- No accounts, no login, no user IDs anywhere (`setUserId` is never called). Play Games (#49) signs the player in with their own Google Play Games profile; the app only reads the Play Games player ID to remember what Play Games confirmed, and never sends it to anyone else.
- Crashlytics is on for everyone in release builds (D17). Non-fatals: converter, ML Kit, encoder, billing, canvas save/load, FileStateStore. Paths and `content://` URIs are scrubbed before sending.
- Firebase Analytics starts off with every consent type denied. It turns on only when the UMP result grants `analytics_storage`. Outside GDPR regions UMP grants everything, so Analytics is on by default there. Events: design doc → Analytics.
- AdMob: rewarded + interstitial. The merged manifest declares `com.google.android.gms.permission.AD_ID`.
- Backup excludes photo canvases, the ledger (allowance counter, ad caps, entitlement cache) and Firebase's identifiers (Crashlytics UUID, Analytics app instance ID, their queues). The Firebase installation ID lives in `no_backup/`. Checked on a device with a local-transport backup (#5).

## Privacy policy

- **URL:** `https://github.com/BrewingBytes/Gemmory/blob/main/docs/privacy-policy.md` (also `PRIVACY_POLICY_URL` in `SettingsScreen.kt`). Public, no login, not a PDF. It changes the moment a PR touching it merges, so merge policy changes before the build that needs them ships.
- **Console:** Policy and programs → App content → Privacy policy → paste the URL.
- Before publishing it anywhere else (a website, GitHub Pages), ask the founder.

## Data safety

Play Console → Policy and programs → App content → Data safety.

### Data collection and security

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | Crashlytics, Analytics, AdMob, Unity Ads (T34), ML Kit and Play Games Services send data off the phone. |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | Firebase, ML Kit and Play Games Services use HTTPS, AdMob uses TLS (Google's SDK disclosures), Unity Ads encrypts all of it in transit (Unity's disclosure). |
| Account creation | **My app does not allow users to create an account** | No accounts or login. Play Games sign-in (#49) uses the player's Google Play Games profile, which Google runs; the app creates no account. Re-check the wording when the Console shows it. |
| Do you provide a way for users to request that their data is deleted? | **No** | Nothing we hold links data to a person. The policy explains uninstall/clear storage resets the IDs and the retention periods (founder call, #5). |
| Independent security review | Leave unchecked | Not done. |

### Data types

Declare only these. Everything else is **not collected**.

| Category → type | Collected | Shared | Processed ephemerally | Required or optional | Purposes (collected) | Purposes (shared) | Which SDK, and why |
|---|---|---|---|---|---|---|---|
| Location → **Approximate location** | Yes | Yes | No | Required | Advertising or marketing; Analytics; App functionality; Fraud prevention, security, and compliance | Advertising or marketing; Analytics; App functionality; Fraud prevention, security, and compliance | AdMob collects and shares the IP address, "which may be used to estimate the general location". Analytics derives a coarse region from the masked IP. Unity Ads collects and shares approximate location for all four purposes (T34). The ad SDKs run for everyone, so it can't be turned off. |
| Financial info → **Purchase history** | Yes | Yes | No | Required | Analytics; Advertising or marketing | Advertising or marketing; Analytics | Analytics logs Play purchase events (product, price, currency) automatically, plus our `vip_purchased` / `remove_ads_purchased`. Unity Ads' disclosure declares purchase history collected and shared for advertising and analytics (T34); the app passes Unity nothing about purchases, but the SDK's declaration is copied as is. Required because outside the EEA/UK/CH there is no opt-out. Payment details are Google Play's, not ours: not declared. |
| App activity → **App interactions** | Yes | Yes | No | Required | Analytics; Advertising or marketing; Fraud prevention, security, and compliance | Advertising or marketing; Analytics; Fraud prevention, security, and compliance | Analytics events (a fresh install's first launch and first gem with its time, T46; canvas started/finished, with a photo canvas's color choice and where it was opened from, a day played, the Tomorrow line tapped, the evening reminder's ask, settings, shown, late and opened events, share, rewarded, interstitial, time-lapse, daily streak length, today's picture started, fill tool used, inventory items earned and spent). AdMob collects and shares "app launch, taps, and video views". Unity Ads collects and shares page views and taps inside its ads only, not during play (T34). |
| App info and performance → **Crash logs** | Yes | No | No | Required | Analytics | — | Crashlytics stack traces, always on (D17). Play's "Analytics" purpose includes diagnosing and fixing crashes. |
| App info and performance → **Diagnostics** | Yes | Yes | No | Required | Analytics; App functionality; Advertising or marketing; Fraud prevention, security, and compliance | Advertising or marketing; Analytics; App functionality; Fraud prevention, security, and compliance | Crashlytics non-fatals and device state at crash time; ML Kit performance metrics and error codes; AdMob "performance of your app and the SDK" (shared); Unity Ads app diagnostics for app functionality and analytics (shared, T34); Play Games Services' own SDK analytics and diagnostics (#49). |
| Personal info → **User IDs** | Yes | Yes | No | Required | App functionality | App functionality | Unity Ads (T34) declares "personal identifiers" collected and shared for app functionality, for everyone who gets ads, so the row is now Required and Shared. Play Games Services (#49): the player's Play Games identity (player ID, gamertag, avatar) is collected by Google's SDK when they use Play Games (not shared); the app reads only the player ID and keeps it on the phone. |
| App activity → **Other actions** | Yes | No | No | Optional | App functionality | — | Play Games Services (#49): unlocked achievements and steps of incremental ones (gameplay progress, event ids only), stored by Google for the player's Play Games profile. Optional for the same reason. |
| Device or other IDs → **Device or other IDs** | Yes | Yes | No | Required | Analytics; App functionality; Advertising or marketing; Fraud prevention, security, and compliance | Advertising or marketing; Analytics; App functionality; Fraud prevention, security, and compliance | AdMob: advertising ID and app set ID (shared). Unity Ads: device identifiers for all four purposes (shared, T34). Analytics: app instance ID (+ advertising ID when ad storage is granted). Crashlytics installation UUID, Firebase installation ID, ML Kit per-installation ID. |

**Not declared, and why:**

- **Photos and videos:** the photo is read and converted on the phone and never transmitted. Play counts data as collected only when it leaves the device. Sharing the time-lapse is a user-initiated transfer to the app the player picks, which Play excludes from "shared".
- **Personal info (name, email, address, phone):** none. No accounts, `setUserId` never called. User IDs are declared only for Play Games (#49, above).
- **Financial info → payment info / credit card:** Google Play handles payment; the app never receives it.
- **Precise location, messages, contacts, calendar, audio, files, health, web browsing, in-app search, other user-generated content:** not collected. (Other actions is declared for Play Games achievements, #49.)
- **App info and performance → Other app performance data:** nothing beyond crash logs and diagnostics.

**Unity Ads (T34, #74), checked 2026-10-21: purposes and rows widened.** Source: Unity's "Google Play data safety section for Unity Ads" (docs.unity.com/en-us/grow/ads/privacy/google-data-safety, read 2026-10-21 for SDK 4.21.0). Unity serves ads only as a bidder inside AdMob mediation; it never sees a photo, canvas or title. Changes above: Approximate location, Diagnostics and Device or other IDs gain App functionality; Purchase history becomes Shared (Advertising or marketing); User IDs becomes Required and Shared. Not declared: Unity's "Other app activity" (app usage times) is collected only when Acquire Optimization is on in the Unity Monetization dashboard, which stays **off** (founder: keep it off, or this row must be added). Crash logs, precise location, name, email and the rest: Unity declares none. Unity offers its own deletion route (its privacy policy); "request deletion" stays **No** for our own data, and the privacy policy points to Unity's. Merged release manifest checked 2026-10-21: Unity adds no permission (its INTERNET, ACCESS_NETWORK_STATE, AD_ID and ACCESS_ADSERVICES_* are already there from AdMob), only its own ad activity, a non-foreground service and an initializer provider. **Founder:** submit the updated form in Play Console before the 0.8.1 build is promoted to closed.

**Remote pictures (#43), re-checked 2026-10-17: no change.** Once a day the app GETs a signed catalog and grid files from `raw.githubusercontent.com` (GitHub, Microsoft). The request carries no identifier, cookie, account or user content (plain `HttpURLConnection`, the platform's default user agent), and the app sends nothing in a body. GitHub sees the IP address and user agent that any download carries, and uses them only to serve the file. No new data type is collected: the app derives nothing from the request, and Approximate location is already declared for AdMob and Analytics. The privacy policy names GitHub under "Who receives data" and in its own "New pictures" section. The files are data (finished GMRY grids, signed), never code, which keeps the download within Play's Device and Network Abuse policy.

**Scheduled drops (T36, #77), re-checked 2026-10-19: no change.** `canvas_started` / `canvas_finished` gain `entry` (gallery | today_card, later reminder | collection | event) and, for a dated drop, `days_since_available` (a count); new `day_played` (entry; once per local day on the first gem, no ids) and `teaser_tapped` (no params). All are App interactions, already declared; no new data type, no picture or photo ids. Drops are downloaded ahead from the same GitHub folder (no new request kind) and kept hidden on the phone until their local date. The privacy policy's event list and its "New pictures" section name them.

**Mystery picture (T43, #84), re-checked 2026-10-20: no change.** `canvas_started` gains `mystery` (true, only for a mystery picture). An App interaction, already declared; no new data type, no ids. Mysteries come in the same signed catalog (no new request kind); the flag is kept in the canvas's `record` file on the phone. The privacy policy's event list names it.

**Collections (T37, #78), re-checked 2026-10-20: no change.** `canvas_started` / `canvas_finished` gain `collection_id` (the newest catalog collection listing the picture) and `entry` = collection; new `collection_completed` (collection_id); `inventory_earned` gains source = collection. A collection id is a content id: it names a set of pictures we publish, the same for every player, so it isn't a user or device identifier and isn't personal data (the one documented exception to "no ids" in `Analytics.kt`). Still App interactions, already declared; no picture, photo or user ids. Collections come in the same signed catalog from the same GitHub folder (no new request kind). Completions (`collections` preferences) are backed up like the unlocks, so a keepsake isn't earned twice after a restore. The privacy policy's event list names it.

**Weekly events (T38, #79), re-checked 2026-10-20: no change.** `canvas_started` / `canvas_finished` gain `event_id` (the newest weekly event listing the picture; its `collection_id` names the event too) and `entry` = event; new `event_reward_unlocked` (event_id, finished_in_window, a count). An event id is a content id like a collection id: the same for every player, not a user or device identifier, not personal data. Still App interactions, already declared; no picture, photo or user ids. Events come in the same signed catalog (no new request kind). The day an event's keepsake was earned joins the completions in the backed-up `collections` preferences. The VIP perk now reads "Every gallery picture unlocked": collection and event keepsakes are earned by playing, VIP too, and stay hidden until then, so the benefit stays accurate (Play subscriptions policy). The privacy policy's event list names it. **Founder:** if the Play Console subscription's benefit text says "Every picture unlocked", change it to "Every gallery picture unlocked".

**Evening reminder (T35, #76), re-checked 2026-10-20: no change.** New events `reminder_prompt_shown` (attempt 1 or 2), `reminder_prompt_result` (granted | declined_in_app | denied_system | blocked), `reminder_settings_changed` (on, minutes since midnight), `reminder_shown` (reason = drop | today | streak | almost_finished), `reminder_late` (minutes) and `reminder_opened` (reason); `canvas_started` / `canvas_finished` / `day_played` gain `entry` = reminder. All are App interactions, already declared; no ids, titles or photo data. The reminder is a local notification made on the phone, from the phone's own data (no push service, no server, no new SDK). Its evening check for new pictures is the same signed GitHub download as the gallery's, capped at 8 s. A reminder started in the background logs only after the saved consent is applied (eng D6). The privacy policy's event list and "What stays on your phone" name it.

**Streak screen and celebration (#101), re-checked 2026-10-21: no change.** New events `streak_celebration_shown` (length, milestone, saved_by) and `streak_screen_opened` (source): App interactions, already declared; no new data type, no ids. The streak's day log (`streak/history`: each day, how it counted, the first canvas id finished that day) stays on the phone and is backed up like the streak preferences: canvas ids only, never photo data. The privacy policy names both.

**Streak nudge (#102), re-checked 2026-10-22: no change.** New events `streak_nudge_shown` (broken = 1 for the repair variant, else 0; once a day) and `streak_nudge_tapped` (target = today | canvas | quick | repair | none); `streak_screen_opened` gains source = nudge and the canvas events' entry gains `streak_nudge`. App interactions, already declared; no new data type, no ids. The day the nudge last showed lives in the "streak" preferences. The evening reminder's streak reason now names the nudge's target, made on the phone as before. The privacy policy names them.

**Streak repair (#102), re-checked 2026-10-22: no change.** New events `streak_repair_offered` (length) and `streak_repair_completed` (vip = 1 for VIP's weekly repair, else 0); `rewarded_offered` / `rewarded_watched` / `rewarded_unavailable` / `grace_unlock_granted` gain reward_type = streak_repair. App interactions, already declared; no new data type, no ids. The last VIP and grace repair days live in the "streak" preferences, backed up like the streak. The privacy policy names them.

**Streak share card (#104), re-checked 2026-10-22: no change.** New event `streak_share_completed` (milestone = 7, 30, 50, 100 or 365) when an app is picked in the share sheet: App interactions, already declared; no new data type, no ids. The card is made on the phone from the streak number and bundled or remote pictures only, never a photo canvas, and leaves only through the player's own share, like the time-lapse. The privacy policy names it.

**Streak freezes (#102), re-checked 2026-10-22: no change.** New events `streak_freeze_earned` (paid = freeze | fills) and `streak_freeze_used` (count); `inventory_earned` / `inventory_spent` gain item = streak_freeze. App interactions, already declared; no new data type, no ids. Freezes live in the inventory file, backed up like the rest of the inventory. The privacy policy names them.

**Launch funnel (T46, #133), re-checked 2026-10-23: no new data type; App interactions text updated.** New events `first_launch` (no params; once, on a fresh install, after the consent form has settled) and `first_gem` (`ms_since_first_launch`, a duration; `source` = photo | bundled | remote; `entry`; once, on a fresh install). Both are App interactions, already declared and consent-gated like every event; no ids, titles or photo data. The app now reads Play's **install referrer** once, at a fresh install's first launch, through the Play Install Referrer library: the read is on the phone, the app sends it nowhere (no event carries it; Firebase's own `first_open` attribution already reads the referrer as part of Analytics), and the raw string is kept on the phone, excluded from backup and device transfer, until T50 uses its picture id. Data read on the phone and never sent off it isn't "collected" in Play's sense, so no row changes. The funnel's own state (first-launch time, whether the two events were logged, the referrer) lives in the `first_run` preferences, excluded from backup and transfer; a `new_player` marker (one flag) is backed up so a restored phone isn't counted as a fresh install. **Founder:** before promotion (C9), re-save Data safety with the App interactions wording above and republish the privacy policy.

**Shared picture landing (T50, #137), checked 2026-10-23: no new data type, no Data safety change.** A share of a bundled or remote picture now adds that catalog picture's id to the Play link's referrer (`utm_content`, e.g. `fox-in-snow`); a photo canvas or the streak card never does, so no user content is in the link. On a fresh install the app reads that id from the install referrer on the phone and opens the picture once; the raw referrer is then deleted from the phone, and the picture's id and the day stay in the `first_run` preferences (excluded from backup and transfer) so it's free to start that day. The canvas events carry `entry` = `share_link` (a value of an existing parameter, App interactions); no event carries the picture's id. Firebase's own `first_open` attribution may record the id as the campaign content, as it already records the other `utm_*` fields (Analytics, already declared). **Founder:** republish the privacy policy (the referrer paragraph changed); Data safety needs no new answer.

**"Where did you find Gemmory?" (T56, #157), checked 2026-10-25: no new data type; App interactions text updated.** At a first-run install's first fresh finish, and only when analytics consent is granted, the completion screen asks where the player found the app. A tap logs `where_found` with `answer` = video | community | friend | play_search | other | skip (a fixed choice, no free text, nothing about the player or their photos); answering adds one photo canvas to the inventory and logs `inventory_earned` with `source` = `where_found`. Both are App interactions, already declared and consent-gated like every event. The question's state (asked, answered or skipped, and the seed that orders the answers) lives in the `first_run` preferences, excluded from backup and transfer; the reward's earn id is in the inventory, which is backed up like every inventory item. **Founder:** before T56's build is promoted, re-save Data safety with the App interactions wording ("answers to an in-app question about how the app was found") and republish the privacy policy; register `answer` as an event-scoped custom dimension (`docs/reading-first-30-days.md`).

**More colors (#29), re-checked 2026-10-18: no change.** `canvas_started` and `photo_canvas_started` gain `colors` (fewer | standard | more, the player's choice, not the palette) and `reward_type` gains `colors`. Both are App interactions, already declared; no new data type. The privacy policy's event list names them (republish pending with the rest).

**Play Games achievements (#49), checked 2026-10-18: two new types, both optional.** Source: Google's Play Games Services data disclosure (developer.android.com/games/pgs/data-collection, latest SDK): it collects the Games account identity (gamertag, avatar) automatically, SDK analytics and diagnostics, and, depending on use, "unlocked achievements" as game service data, all over HTTPS; players delete it from their Play Games profile. The app uses achievements only (no leaderboards, friends, saved games or events), so the friends list is never requested. Declared as Personal info → User IDs and App activity → Other actions, collected, not shared (Google stores them for the player's own profile; nothing goes to a third party), Optional (only players who use Play Games), purpose App functionality. Diagnostics already covers the SDK's own diagnostics. Achievements carry event ids only: no photo, title or canvas data. No new Analytics event (founder, 2026-10-18), so App interactions is unchanged. Target audience (18+) and the ads answers don't change. The privacy policy has an "Achievements" section and names Play Games under "Who receives data". "Do you provide a way for users to request that their data is deleted?" stays **No** for our own data; Play Games data is deleted by the player in their Play Games profile, which the policy points to.

**In-app updates (1.0.10), checked 2026-12-02: founder to confirm no Data safety change.** The app adds Play's In-App Updates library (`com.google.android.play:app-update`). Google's page (developer.android.com/guide/playcore/in-app-updates, data section) says the library sends device metadata, the app version and the installed modules and asset packs to Play to find an update and its size, encrypted, kept for a fixed period, handled by the Play Store under the Play terms. The app sends nothing new itself: the minimum version comes from the signed catalog already fetched from GitHub (#43, a new top-level `minAndroidVersionCode`), and the two new events `update_prompted` and `update_declined` (`kind` = immediate | flexible) are App interactions, consent-gated like every event. **Founder:** confirm in Data safety that App info and performance → Diagnostics and Device or other IDs already cover the library's device metadata (they do for Crashlytics and AdMob). The privacy policy names the two events (it updates when its PR merges).

**Rate and Share in Settings (#210), checked 2026-12-02: no new data type.** Two rows: Rate opens Play's page for the app, Share hands the system share sheet a fixed line and the `utm_source=invite` Play link (no user content, nothing about the player). Two new events, `rate_app_tapped` and `share_app_tapped`, with no parameters: App interactions, already declared and consent-gated like every event. The privacy policy names them.

**How to play (#211), checked 2026-12-02: no new data type.** A static help screen; Show tips again clears the three hint flags on the phone. Two new events with no parameters, `how_to_play_opened` and `tips_reset`: App interactions, already declared and consent-gated. The privacy policy names them.

**"Republish the privacy policy"** in the older entries above means merging the change to `docs/privacy-policy.md`: the URL in Play Console is that file on `main`, so it's live as soon as the PR merges. Nothing else to do.

**"Shared" vs "service provider":** Crashlytics, Analytics (with sharing settings off, see Firebase Console below) and ML Kit process data for us, so they are not "shared". AdMob's disclosure says it "collects and shares" its four types, and Unity's marks every type it collects as shared, so every type either ad SDK touches is marked shared.

**Re-check this section when:** the app starts talking to a new server (GitHub for remote pictures #43 was checked, above), an SDK is added or updated (re-read its Play data disclosure page), Analytics is linked to AdMob or Google Ads, Google signals or data sharing is turned on, a user ID or account is added, or an event starts carrying new data.

## Other App content declarations

| Declaration | Answer | Why |
|---|---|---|
| **App access** | All functionality is available without any access restrictions | No login. Paid features are bought through Play; reviewers can open the paywall. |
| **Ads** | Yes, my app contains ads | AdMob rewarded + interstitial, with Unity Ads bidding through AdMob mediation (T34). Play shows the "Contains ads" label. |
| **Advertising ID** | Yes, uses advertising ID. Purposes: Advertising or marketing; Analytics; Fraud prevention, security, and compliance | The manifest declares AD_ID (merged from AdMob). Must match the Data safety purposes. |
| **Content rating** (IARC questionnaire) | Category: **Game**. Violence, fear, sexuality, language, controlled substances, crude humour, simulated gambling, real-money gambling, loot boxes / random paid items: **No**. Users interact or exchange content with other users: **No** (sharing goes out through the Android share sheet; there is no in-app communication). Shares the user's physical location with other users: **No**. Allows purchase of digital goods: **Yes**. Web browser or search engine: **No**. | Expected result: PEGI 3, ESRB Everyone, USK 0, IARC 3+, with an "In-App Purchases" notice. Bundled pictures are landscapes, animals, flowers, a couple and The Starry Night: no rated content. Live since 2026-11-25 (re-rated when open testing and production countries were set up): IARC Global Rating ID `f47e0aa2-8af8-81e1-8ab0-3fcadc20722c`, which other IARC storefronts (e.g. Samsung Galaxy Store) accept in place of a new questionnaire. The App Store isn't IARC (App Store below). |
| **Target audience and content** | Age groups: **18 and over** only. Unintended appeal to children: **No** | AGENTS.md: adults only, not directed at children. Selecting 18+ keeps the app out of the Families policy and AdMob's child-directed treatment. The listing must not court children (no cartoon mascots, no "kids" wording). |
| **News app** | No | |
| **Government apps** | No | |
| **Financial features** | My app doesn't provide any financial features | Selling VIP isn't a financial feature. |
| **Health apps** | My app does not have any health features | |
| **Photo and video permissions** | Nothing to declare | The Photo Picker needs no media permission; the manifest has none. |
| **Notifications and alarms** (T35) | Nothing to declare | `POST_NOTIFICATIONS` (asked for on Android 13+ after the player says yes to the evening reminder) and `RECEIVE_BOOT_COMPLETED` (re-arms the reminder after a reboot) need no Play declaration. No `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM`: the reminder uses an allow-while-idle alarm, best effort, so the exact-alarm declaration doesn't apply. |
| **Foreground service permissions** | Nothing to declare | The merged manifest has `FOREGROUND_SERVICE` from WorkManager (AdMob) but no `FOREGROUND_SERVICE_*` type permission. Declare only if Play asks. |
| **App category** (Store settings) | Game → **Puzzle** | Diamond painting is paint-by-numbers. |
| **Contact details** | Email andrei.serban@brewingbytes.com; website optional | Must be monitored. |

## Store listing check

Before submitting each listing change, check:

- [ ] Title "Gemmory: Diamond Painting" (25 of 30 characters, as live on Play; each locale leads with its own search term for diamond painting, #209). The full description is at least 3,000 characters (Japanese 1,400), which `ListingTest` checks. No "free", "best", "#1", ranking or price words in the title or icon.
- [ ] Short description (≤80) and full description: every claim is true of the current build. "Your photos never leave your phone" is true (ML Kit sends diagnostics only, never images). Don't promise features that aren't shipped (more colours). The streak gift wheel is free (never bought), so it needs no odds disclosure for paid random items, but its odds are shown in the app.
- [ ] The full description mentions ads and the VIP subscription honestly, with no fake urgency.
- [ ] Screenshots and the feature graphic show the real app (StoreScreenshots + the app's own time-lapse output). No device frames of other brands, no awards or ratings we don't have.
- [ ] Nothing aimed at children: no cartoon characters, no "for kids".
- [ ] Translations (T49): add our own for de-DE, es-ES, es-419, pt-BR, fr-FR, it-IT, ro, pl-PL, tr-TR, hu-HU, bg and ja-JP from `tools/store/listing/<locale>/` with the framed screenshots (README → Store listings), and close "Import translations with AI" for the rest. Each listing says the same things as the English one, ads and VIP included. Languages without a native review yet are listed in `docs/todos.md` → Localization.
- [ ] Contact email and privacy policy URL filled in.

## Firebase Console settings (decided 2026-10-15)

Project `gemmory-3e776`.

1. **Analytics data retention: 2 months.** Firebase Console → Project settings → Integrations → Google Analytics → open the property in Google Analytics → Admin → Data collection and modification → Data retention → Event data retention **2 months**, "Reset user data on new activity" **off** → Save. Standard reports keep their aggregates; only user-level Explorations older than 2 months go.
2. **Google signals: off.** GA Admin → Data collection and modification → Data collection → Google signals data collection **off**.
3. **Data sharing: Technical support only.** GA Admin → Account settings → Data sharing settings: Google products & services **off**, Modeling contributions & business insights **off**, Technical support **on**, Recommendations for your business **off**. This keeps Analytics a service provider (Data safety: Analytics rows not shared).
4. **No ads links.** GA Admin → Product links: no AdMob, Google Ads or other ads links. Linking makes Analytics data usable for ads: re-do Data safety first.
5. **Data processing terms.** Firebase Console → Project settings → Privacy (or General → "Data privacy") → accept the Firebase **Data Processing and Security Terms**; GA Admin → Account settings → accept the **Data Processing Amendment**. Needed for GDPR processor terms.
6. **Crashlytics:** no settings to change. Crash data is kept 90 days by Google.

## Restrict the Android API key (Google Cloud Console)

`google-services.json` is committed (public repo), so the key must only work for our app.

1. Collect the SHA-1 fingerprints:
   - **App signing key:** Play Console → Test and release → Setup → **App signing** → "App signing key certificate" → SHA-1.
   - **Upload key:** same page, "Upload key certificate" → SHA-1. It should be `97:F7:D0:BA:23:7F:4C:58:03:B3:24:DA:7A:87:AF:B0:61:C7:0B:45` (read from the 0.2.4 AAB with `keytool -printcert -jarfile`).
   - **Debug key** (only needed for debug builds with `-Pgemmory.firebaseInDebug=true`): `2C:5B:E7:17:2E:EA:94:6B:38:FB:17:0B:81:28:3A:6E:90:7C:5D:39` (this Mac's `~/.android/debug.keystore`).
2. Google Cloud Console → select project **gemmory-3e776** → APIs & Services → **Credentials** → API keys → open **"Android key (auto created by Firebase)"** (it starts with `AIzaSyBB`, the `current_key` in `google-services.json`).
3. **Application restrictions** → **Android apps** → Add: package `com.brewingbytes.gemmory` + app-signing SHA-1; Add again: same package + upload SHA-1; Add again: same package + debug SHA-1 (optional).
4. **API restrictions:** leave the list Firebase set (it is already limited to Firebase APIs). Don't remove entries: Crashlytics and Firebase Installations stop working silently.
5. Save. Changes take up to 5 minutes.
6. **Check it worked** (same day): on `gemmory_play`, install the current build from Play, accept the consent form and open the app twice. Within a few minutes the version must show in Firebase Console → Crashlytics (crash-free statistics count its users) and in Analytics → Realtime. If not, `adb logcat | grep -i -E "firebase|installations|403"` shows `API_KEY_ANDROID_APP_BLOCKED` or `PERMISSION_DENIED`: re-check the SHA-1s (the Play build is signed with the app-signing key, not the upload key). To roll back, set Application restrictions to None.

### The iOS API key (T65 Stage 2)

`iosApp/iosApp/GoogleService-Info.plist` is committed too, with its own key ("iOS key (auto created by Firebase)", the plist's `API_KEY`). Same page → open it → **Application restrictions** → **iOS apps** → add the bundle ID `com.brewingbytes.gemmory` → leave the API list as Firebase set it → Save. **Check it worked:** a Debug simulator build launched with `-firebase` (README → iOS) still shows in Crashlytics and Analytics → Realtime; a blocked key logs `API_KEY_IOS_APP_BLOCKED` in the simulator's log (`xcrun simctl spawn booted log show --last 5m --predicate 'process == "Gemmory"' | grep -i 403`).

## Test Lab CI credentials (Google Cloud Console)

The encoder smoke job (`.github/workflows/testlab.yml`, #11; README → "Encoder smoke on Firebase Test Lab") logs in to project `gemmory-3e776` with Workload Identity Federation: GitHub's short-lived OIDC token is exchanged for the service account below, and only workflows in `BrewingBytes/Gemmory` can do it. No key is created, so there is nothing to leak or rotate. Test Lab gets the debug APKs and the tests' synthetic canvases only, never a player's photo, so the Data safety answers don't change.

1. **APIs.** Google Cloud Console → project **gemmory-3e776** → APIs & Services → Library → search and **Enable** each: **Cloud Testing API**, **Cloud Tool Results API**, **IAM Service Account Credentials API**, **Security Token Service API**.
2. **Service account.** IAM & Admin → Service Accounts → **Create service account**: name `test-lab-ci` (ID `test-lab-ci`) → Create and continue → role **Basic → Editor** → Done. Don't open its Keys tab. Editor is the role Firebase's Test Lab CI guide names; the job also reads videos from Test Lab's results bucket with it.
3. **Pool.** IAM & Admin → **Workload Identity Federation** → Create pool: name `github`, pool ID `github` → Continue.
4. **Provider** (same wizard): provider **OpenID Connect (OIDC)**, name `github-actions`, provider ID `github-actions`, issuer URL `https://token.actions.githubusercontent.com`, audiences **Default audience** → Continue → attribute mapping: `google.subject` = `assertion.sub`, add `attribute.repository` = `assertion.repository` → **Add condition**: `assertion.repository == 'BrewingBytes/Gemmory'` → Save.
5. **Let the repo use the account.** Open the `github` pool → **Grant access** → "Grant access using service account impersonation" → service account `test-lab-ci` → principals: "Only identities matching the filter", attribute `repository`, value `BrewingBytes/Gemmory` → Save. Dismiss the "Configure your application" download: the job needs no config file.
6. **Provider name.** Pool `github` → provider `github-actions`: copy the resource name `projects/<project number>/locations/global/workloadIdentityPools/github/providers/github-actions` (the "Default audience" URL minus `https://iam.googleapis.com/`).
7. **GitHub secrets.** github.com/BrewingBytes/Gemmory → Settings → Secrets and variables → Actions → **New repository secret**, twice:
   - `GCP_WORKLOAD_IDENTITY_PROVIDER` = the resource name from step 6.
   - `GCP_TEST_LAB_SERVICE_ACCOUNT` = `test-lab-ci@gemmory-3e776.iam.gserviceaccount.com`.
8. **Test Lab once.** Firebase Console → project → Run (or DevOps & Engage) → **Test Lab**: open it once so the project is set up for it. Stay on Spark: its 5 physical-device runs a day cost nothing; Blaze would bill past 30 free minutes a day ($5 per device-hour).
9. **Check it worked:** GitHub → Actions → **Test Lab** → Run workflow → tick "Only print the physical-device catalog" → Run. It must go green with the device table in the run summary. `Permission 'iam.serviceAccounts.getAccessToken' denied` means step 5 is missing; `unauthorized_client` means the condition in step 4 doesn't match the repo name.

To revoke: delete the provider (or the `test-lab-ci` account); the secrets are then useless.

## App Store (iOS)

What Gemmory declares in App Store Connect, and why (plan `docs/designs/gemmory-ios.md`: CEO D9, eng D11, D17, design D8). The founder enters every answer by hand. The same rule as Play applies: when an iOS SDK, an event, a permission or a backup rule changes, update the matching row here, then [privacy-policy.md](privacy-policy.md) → On iPhone and iPad, then App Store Connect. iOS ships in stages, so each row names the stage that first needs it.

**Age rating** (CEO D9, "honest rating"; App Store Connect → the app → App Information → Age Rating):
- Answer the questionnaire honestly for what the app contains: no violence, fear, sexual content, profanity, drugs, gambling, contests, loot boxes or paid random items (the gift wheel is free), no unrestricted web access and no user-to-user communication (sharing goes out through the iOS share sheet). Mark that the app contains ads. Take the tier Apple gives; don't raise it to look "adult", don't lower it.
- **Not the Kids category**, and "Made for Kids" stays off. The category is Games → Puzzle, as on Play.
- Child-directed ad flags stay off: AdMob `tagForChildDirectedTreatment` and `tagForUnderAgeOfConsent` unset, Unity not child-directed. The AdMob iOS app's settings say "not directed at children".
- The audience is adults, as on Play's "18 and over" (AGENTS.md). The listing must not court children: no cartoon mascots, no "kids" wording, the same rule as Play's Store listing check.

**App Privacy** (the nutrition labels; App Store Connect → App Privacy). The answers mirror Play's Data safety above, read against Apple's categories. They are entered at Stage 2 (Firebase) and redone at Stage 3 (ads, StoreKit), and the Stage 3 gate is that the labels, the privacy manifest and the ATT prompt agree with the traffic the SDKs actually send.

| Apple data type | Linked to the user | Used to track | Purposes | Which SDK, and why |
|---|---|---|---|---|
| Diagnostics → Crash data, Performance data, Other diagnostic data | No | No | App functionality, Analytics, Third-party advertising | Crashlytics, always on (D17); AdMob and Unity ad performance (Stage 3) |
| Usage data → Product interaction | No | Yes | Analytics, Third-party advertising | Firebase Analytics events, only after UMP consent (Stage 2); Unity's declared app-interaction use (Stage 3) |
| Usage data → Advertising data | Yes | Yes | Third-party advertising | AdMob, Unity (Stage 3) |
| Identifiers → Device ID | Yes | Yes | Third-party advertising, Analytics, App functionality | the IDFA (read only when ATT is allowed, Stage 3) and the Firebase installation ID (Stage 2). Not the IDFV: Info.plist turns Analytics' IDFV collection off (T65) |
| Identifiers → User ID | Yes | No | App functionality | Unity's declared "personal identifiers", as on Play (Stage 3) |
| Location → Coarse location | Yes | Yes | Third-party advertising, Analytics | IP-derived region (AdMob, Unity, Analytics) |
| Purchases → Purchase history | Yes | Yes | Analytics, Third-party advertising | Analytics purchase events, our `vip_purchased` / `remove_ads_purchased` and the family-shared tag (`entitlement_source`, eng D26); Unity's declared purchase-history use (Stage 3) |

- **"Used to track" is a plain Yes in App Store Connect** wherever the ad SDKs use the data across other companies' apps; the ATT prompt is what makes that allowed, it doesn't change the answer. "Linked" follows Apple's definition (the ad SDKs tie it to a device identifier), so it is Yes there; our own Crashlytics and Analytics data stays not linked (no user ID, `setUserId` never called).
- **Not declared:** Photos or Videos (read and converted on the phone, never sent; a share is the player's own transfer), contact info, user content, browsing and search history, precise location, health, financial info (Apple handles payment). Game Center is Apple's own service, so its data is Apple's, not ours.
- **Check at Stage 3** against each SDK's own privacy manifest (GMA, UMP, Unity, Firebase) and Apple's generated privacy report (Xcode → the archive → Generate Privacy Report). Where an SDK declares more than this table, the table widens; it never narrows below what an SDK declares.

**Privacy manifest** (`iosApp/…/PrivacyInfo.xcprivacy`, Stage 2, widened at Stage 3):
- `NSPrivacyTracking` is true from Stage 3 (ads). Our own `NSPrivacyTrackingDomains` stays empty: our code contacts no tracking domain, and the ad SDKs' manifests declare theirs. Copying their domains into ours would let iOS block them for ATT-denied players, who should still get non-personalized ads.
- `NSPrivacyCollectedDataTypes` lists exactly the App Privacy table above.
- `NSPrivacyAccessedAPITypes` lists the required-reason API uses in our binary with their reason codes: `UserDefaults` (CA92.1, the app's own settings), file timestamps (C617.1, the save and sweep code), and system boot time or disk space if the binary calls them. Kotlin/Native and Compose (Skiko) are linked statically into the app, so their calls count as ours: decide from the archive's symbols and App Store Connect's ITMS-91053 warnings, not from our Kotlin alone. Third-party SDKs bring their own manifests; the archive's privacy report must show them all aggregated.
- **What Stage 2 declares** (T65 PR 7, `iosApp/iosApp/PrivacyInfo.xcprivacy`, pinned by `PrivacyManifestTest`): `NSPrivacyTracking` false and no tracking domains (nothing tracks before the ads). Collected, none used to track: Crash data, Performance data and Other diagnostic data (not linked; App functionality, Analytics), Product interaction (not linked; Analytics), Device ID (the Firebase installation ID; linked; Analytics, App functionality) and Coarse location (IP-derived; linked; Analytics). Stage 3 adds tracking, Advertising data, User ID, Purchase history and the Third-party advertising purpose, and turns "Used to track" on per the table. Required reasons, from the linked app's symbols (2026-12-14): `UserDefaults` CA92.1 (`DefaultsStore`), file timestamps C617.1 (`stat`/`fstat`: `IosFileStore` and the runtime) and disk space E174.1 (`IosVideoEncoder`'s free-space check before a video). No system boot time: Kotlin/Native's clock is `clock_gettime_nsec_np`, which isn't on Apple's list (the static framework references `mach_absolute_time`, but the link strips it). Recheck with `nm -u` on the app's binary (`Gemmory`, or `Gemmory.debug.dylib` in Debug), not on the framework archive, when a dependency moves.

**ATT** (design D8). `NSUserTrackingUsageDescription` in `InfoPlist.xcstrings`, all 11 languages plus English (required: without it the prompt can't show and App Review rejects the build). No IDFA is read unless the player allows tracking. Timing and the UMP-declined rule: design-system → iOS → App Tracking Transparency.

**Photos stay on this device** (eng D11; AGENTS.md "photo data is excluded from cloud backup and device transfer"):
- PHPicker needs no photo-library permission. The only Photos string is the add-only `NSPhotoLibraryAddUsageDescription`, for "Save Video" in the share sheet.
- Photo canvases live under `Application Support/canvases/photo/`, are `isExcludedFromBackup` from creation (no iCloud or computer backup), and are AES-GCM encrypted with a Keychain key that is `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly` and never synchronizable. A copy that reaches another iPhone (Quick Start, an encrypted computer backup) can't be decrypted, and the app deletes it there. The ledger (`ledger`: allowance counter, ad caps, entitlement cache) and the downloaded catalog (`remote`) are excluded from backup too.
- The picked photo's temporary copy (`tmp/`) is deleted right after decode; exported videos (`Caches/timelapse/`) aren't backed up by iOS. Both are swept at launch.
- The widget's App Group container holds only the streak snapshot, never photo data.
- Tests: `PhotoCipherTests` (XCTest of the Swift CryptoKit cipher: a box opens under its own key, after a new instance too, and not under another), and composeApp's `SealedFileStoreTest` on the iOS simulator: another phone's file → unreadable → deleted, a locked device leaves files alone, the launch sweep deletes only canvases sealed elsewhere, and the iOS BackupRules mirror (every photo-derived path excluded, those under `canvases/photo` encrypted).

**Purchases** (eng D17, design D7). Family Sharing is switched on in App Store Connect for the VIP subscription and `remove_ads` only at the Stage 5 submission: once on, Apple never lets it be turned off. Entitlements are per store, with no carry-over from Google Play. The Paywall carries working Terms of Use (Apple's standard EULA unless we write our own) and Privacy Policy links, plus Restore (App Review 3.1.2).

**Other App Store Connect answers:**

| Field | Answer | Why |
|---|---|---|
| Privacy Policy URL | the same URL as Play (Privacy policy above) | One policy, with its iOS section |
| Export compliance (`ITSAppUsesNonExemptEncryption`) | `false` in Info.plist | Only Apple's built-in encryption (HTTPS, CryptoKit for photo files on the device), which is exempt |
| Sign-in required | No | No accounts; App Review can open everything, the Paywall included |
| Content rights | Contains third-party content: Yes, with the rights to use it | Bundled and remote pictures: `tools/bundled/PROVENANCE.md`, `tools/remote/PROVENANCE.md`; sounds and music: `tools/sounds/PROVENANCE.md` |
| Store listing | the Play listing check applies: title, honest claims, ads and VIP named, no children's appeal, 11 languages | Guideline 2.3.10: no Google Play, Android or Play badge in the screenshots, text or preview video |

**CI secrets and their rotation:** iOS signing and TestFlight (T60) below. Add a row there for any new secret, with its rotation.

## iOS signing and TestFlight (T60)

An `ios-v<marketing>+<build>` tag runs the `testflight` job in `.github/workflows/ios.yml` (eng D19; workflow.md → iOS): a signed Release archive, the upload to TestFlight, and the dSYMs to Crashlytics. It needs a paid Apple Developer Program membership (a free Personal Team can't upload) and these one-time steps. Nothing here touches a player's photo.

1. **App record.** App Store Connect → Apps → **+ New App**: platform iOS, name Gemmory, bundle ID `com.brewingbytes.gemmory` (register it under Certificates, Identifiers & Profiles → Identifiers first if it isn't listed), SKU `gemmory-ios`.
2. **Distribution certificate.** developer.apple.com → Certificates → **+** → **Apple Distribution**, from a CSR made on the Mac (Keychain Access → Certificate Assistant → Request a Certificate From a Certificate Authority, saved to disk). Download it, double-click it into the login keychain, then in Keychain Access select the certificate *with its private key* → Export → `.p12` with a strong password.
3. **Profile.** Profiles → **+** → Distribution → **App Store Connect** → App ID `com.brewingbytes.gemmory` → the certificate from step 2 → name it `Gemmory App Store` → download the `.mobileprovision`.
4. **API key.** App Store Connect → Users and Access → Integrations → App Store Connect API → Team Keys → **+**: name `github-testflight`, access **App Manager** (enough to upload; signing is done with the certificate, not by Apple's cloud). Download the `.p8` once (it can't be downloaded again), and note the Key ID and the Issuer ID above the table.
5. **GitHub secrets.** github.com/BrewingBytes/Gemmory → Settings → Secrets and variables → Actions → New repository secret:
   - `IOS_TEAM_ID` = the 10-character team ID (Membership details).
   - `IOS_DIST_CERT_P12` = `base64 -i dist.p12 | pbcopy`, and `IOS_DIST_CERT_PASSWORD` = its export password.
   - `IOS_PROVISIONING_PROFILE` = `base64 -i Gemmory_App_Store.mobileprovision | pbcopy`.
   - `ASC_KEY_ID`, `ASC_ISSUER_ID`, and `ASC_KEY_P8` = the whole `.p8` file's text.
   - No Firebase secret: the iOS app's `GoogleService-Info.plist` is committed (`iosApp/iosApp/`, since T65 Stage 2; it names the Firebase app and isn't a secret, like `google-services.json`), and the job sends the dSYMs with it and the `upload-symbols` of the Firebase SDK the app was built with. A failed upload keeps the dSYMs as the `ios-dsyms-…` artifact.
6. **TestFlight group.** App Store Connect → the app → TestFlight → Internal Testing → **+** a group with yourself, so each processed build reaches your phone.
7. **Check it worked:** `git tag ios-v0.0.1+1 && git push origin ios-v0.0.1+1`. The job goes green, the build shows under TestFlight after Apple processes it, and Crashlytics → dSYMs lists the build's UUID.

Delete the local `.p12`, `.mobileprovision` and `.p8` copies once the secrets are saved; keep the `.p12` and its password in the password manager.

**Rotation.** The API key doesn't expire. Revoke it (Integrations → the key → Revoke) and make a new one when anyone who saw it leaves or a secret may have leaked, then replace the three `ASC_*` secrets. The distribution certificate and the profile expire after a year: about a month before (Apple emails), repeat steps 2-3 and replace `IOS_DIST_CERT_P12`, `IOS_DIST_CERT_PASSWORD` and `IOS_PROVISIONING_PROFILE`. Installed TestFlight and App Store builds keep working when a distribution certificate expires.

## Production gate (D18)

Production opens only when both checks pass. Everything else from the closed test (percentages, retention, share rate) is informational: about 6-10 consented people each, too few to decide anything.

Check on the build that will be promoted (filter by its version), over the last 7 days of the closed test:

1. **Crash-free users ≥ 99%.** Firebase Console → Crashlytics → filter the version → "Crash-free statistics" → crash-free users. With ~20 testers, one crashing tester is ~95%, so in practice the gate means no tester crashed on that build. Cross-check Play Console → Android vitals → user-perceived crash rate (it must not be flagged).
2. **No unrecovered save-load failures.** Firebase Console → Crashlytics → filter the version → Event type **Non-fatals** → search `CanvasStorageException`, then `RedactedException` (a report whose message named a file path is sent as a `RedactedException` whose message starts with `com.brewingbytes.gemmory.storage.CanvasStorageException:`; an unreadable save file does this). Any of them whose message contains **`: damaged,`** blocks production (the canvas couldn't be loaded and there was no good last save). These are informational, not blocking: `recovered from last good save` (the player lost at most 5 s), `write failed` (disk errors other than full), `won't overwrite a newer save`, and FileStateStore `FileStoreException`s (`IOException`s before T64; ledger, inventory, streak history and achievements, not canvas progress). A spike in any of them still needs a look before promoting.

Record each check (date, version, both numbers) in the PR or release notes that promotes the build.

### Launch log

- **2026-11-25, 1.0.4 (26), gate passed:** crash-free users 100% (no tester crashed), no `: damaged,` save-load failures. Production access granted the same day.
- **2026-11-25, open testing live** with 1.0.4 in 175 countries (every country except Russia and Belarus, which have no Play billing or AdMob serving, and Vietnam, which asks games for a local license; new countries are added automatically). Pre-registration skipped: AdMob can't link an app nobody can download. AdMob's store search didn't find the open-testing listing that day.
- **2026-11-25, soft launch:** 1.0.4 (ads off, #203) sent to production at full rollout in the same countries as open testing. It is "soft" in that it has no ads and no promotion yet: the channel links (docs/channel-links.md) start once ads are on. Ads come with 1.0.5 (`gemmory.ads.enabled=true`) after AdMob links the production listing and its readiness review passes (#74).
- **2026-11-25, AdMob linked and ready:** the production listing was linked in AdMob the day it went public, and the app readiness review passed the same day ("Ready", ad serving enabled). The Unity mediation groups were created on the v2 ad units. Ads go on with 1.0.5 (27). Data safety and the ads declaration re-read for it: no change, since the ad SDKs shipped in every version and only their start was switched off.

## In-app review (T39)

The prompt is on in every build from 0.8.4 (20) (T52, review prompt always on; CEO C8): there is no catalog switch and nothing to flip. Testers on the closed track get Play's private-feedback sheet, since reviews from a closed track are private anyway. Phones on 0.8.1 never ask, since their switch was never set. Turning it off takes a new release (C7: no kill switch).

**What it does:** at most 3 attempts per install, at 3, 10 and 25 finished pictures, at least 14 days apart, never on the day of the player's first finish, only on the gallery after leaving a fresh finish's completion screen, and only when that return has no reminder ask and isn't a reward return (design system, One interruption per return). Play draws and rate-limits the sheet and never says whether it showed, so every attempt counts. Analytics: `review_requested` (attempt). The counter (attempts made, the day of the last, the player's first-finish day) is in the `review` preferences, which are backed up. Nothing about the player or their photos is sent: the sheet is Play's own.

## Real ads (T34)

Design: [docs/designs/ad-mediation.md](designs/ad-mediation.md). AdMob serves rewarded and interstitial ads, and Unity Ads bids in the same auction through AdMob mediation (adapter `com.google.ads.mediation:unity`). No app code picks between the two.

**The ads switch (#203).** `gemmory.ads.enabled` in `gradle.properties`. False ships a release that never starts the ad SDK: no `MobileAds.initialize`, no Unity `privacy.consent` write, no ad loads, no video offers, and every video's reward is free. UMP still runs (first-launch form where required, Settings → Privacy choices), because it is also Firebase Analytics' Consent Mode v2 (#12). 1.0.0-1.0.4 shipped with it false; it is **true from 1.0.5 (27)**, after AdMob linked the production listing on 2026-11-25. The SDKs shipped in every version, so Data safety and the ads declaration didn't change either way.

**IDs.** The three production AdMob IDs are committed in `gradle.properties`. The ad units are "Rewarded v2" and "Interstitial v2" (2026-11-25): the first two units had "Partner bidding" ticked (for another mediation platform, which can't be undone and keeps a unit out of AdMob mediation), so their mediation group picker stayed empty; never tick it on a Gemmory unit. Release builds use them (the app ID through `manifestPlaceholders`, the units through `BuildConfig`), and `:shared:validateReleaseAdIds` fails the release build on a missing, blank or test-publisher ID. The Unity Game ID and placement IDs are entered only in the AdMob console (each unit → bidding sources → Unity Ads).
1.0.7 (ad spots) added four units on 2026-11-27, with "Partner bidding" left unticked: `completion_bonus`, `daily_chest` and `double_wheel` (rewarded, in the Rewarded mediation group, each mapped to Unity Game ID `800406589` and placement `BP_Rewarded_Android`) and `rewarded_interstitial` (rewarded interstitial, AdMob demand only: Unity's adapter has no rewarded interstitial format). Their IDs are `gemmory.admob.bonusUnit`, `giftUnit`, `againUnit` and `rewardedInterstitialUnit` in `gradle.properties`.

**Consent.**
- GDPR: Unity Ads is a custom ad partner in the AdMob Privacy & messaging GDPR message. The adapter forwards UMP's `IABTCF_AddtlConsent` to Unity, and the app never writes `gdpr.consent`.
- US states: a published US-states message lists Unity Ads. The app writes Unity's `privacy.consent` from the GPP string UMP stores (`ads/UsPrivacy.kt`): false on any sale, sharing or targeted-ads opt-out, true with no US section, false and a non-fatal when the string doesn't decode. The write happens after each consent update (every launch, the first-ad form, Settings → Privacy choices) and always before `MobileAds.initialize`.

**No friendly clicks.**
- An Android phone of ours that runs the Play build is registered as an AdMob test device (AdMob → Settings → Test devices) and a Unity test device (Unity dashboard → Monetization → Settings → Test device, by advertising ID), because AdMob's test devices don't cover mediated Unity demand. Since 1.0.5 the founder plays on an iPhone, so no Android phone of ours runs the Play build; ad checks run on the emulator, which AdMob always treats as a test device.
- During the closed test Unity's project-wide test mode was forced on; the founder switched it off on 2026-11-25 for 1.0.5. The SDK itself starts in production mode (logcat `UnityAds: Initializing SDK … in production mode`); an emulator still gets test creatives because AdMob marks every emulator request "sent from a test device".
- Testers get a written "please don't tap ads" note.
- Check on the founder's phone: AdMob fills both units (test ads).
- Unity is set up (Game ID `800406589`, placements `BP_Rewarded_Android` and `Interstitial_Android`, not child-directed). The two AdMob mediation groups (Rewarded and Interstitial, Android, Unity Ads bidding) were created on 2026-11-25, once the v2 ad units existed: the first units had "Partner bidding" ticked, which keeps a unit out of AdMob's mediation group picker.

**app-ads.txt.** `app-ads.txt` sits at the root of `https://brewingbytes.github.io/` (repo `BrewingBytes/brewingbytes.github.io`), with the AdMob line plus Unity's lines, and that site is the Play developer website. AdMob verifies it only after the app is linked to its public listing (production launch).

**Rollback.** If Crashlytics shows a crash or ANR cluster with Unity SDK frames, or Play vitals regress after the release, disable Unity Ads as a bidding source on both AdMob units. That needs no release, and AdMob demand keeps serving. The SDK removal then ships in the next version.

**Production launch** (tracked in #74's checklist):
- Link the AdMob app to the public listing and pass the readiness review. **Done 2026-11-25**: linked the day production went live, status "Ready", ad serving enabled the same day.
- Create the two mediation groups (Rewarded and Interstitial, Android), each with Unity Ads as a bidding source mapped to Game ID `800406589` and its placement. **Done 2026-11-25.** Then check in Ad Inspector (emulator, 1.0.5) that Unity Ads (Bidding) fills both units.
- app-ads.txt shows "Verified" (AdMob → Apps → Gemmory → App settings → app-ads.txt; the crawl can take up to a few days after linking).
- Unity test mode off. **Done 2026-11-25.**
- Non-zero AdMob earnings within 7 days.
