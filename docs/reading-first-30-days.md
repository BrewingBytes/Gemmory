# Reading the first 30 days

How to read every success criterion of rounds 1-3 (and iOS's after-launch bars) once Gemmory is in production: which event or report answers it, and how much the number can be trusted. The criteria themselves live in the design docs ([round 1](designs/gemmory.md) → Success Criteria, [round 2](designs/gemmory-round2.md), [streak](designs/streak-screen.md) O5, [round 3](designs/gemmory-round3.md), [ads](designs/ad-mediation.md)); the events and their params are listed in round 1's Analytics section. Built with T46 (launch funnel, #133).

## Before you read a number

- **Consented players only.** In the EEA, the UK and Switzerland, Analytics sees only the players who said yes in the consent form; everywhere else it's on by default. So every Firebase rate is a rate among consented players, and Europe is under-counted. Play Console reports (installs, ratings, store listing) count everyone.
- **The floor: 100.** A rate counts only once its denominator has at least **100 consented players** (for the first session: 100 `first_launch` events). Below that, write the count ("23 of 41"), not a percentage. Every percentage you write down carries its N.
- **Localized markets are one bucket.** Until each language has 100 players of its own, pool the 11 localized languages (de, es, pt-BR, fr, it, ro, pl, tr, hu, bg, ja) into one "localized" bucket and compare it with English. Never read a single small market on its own.
- **The denominator is `first_launch`, not `first_open`.** `first_launch` fires once, on a fresh install only, after the consent form has settled (T46). Firebase's automatic `first_open` fires again on a restored phone and isn't gated the same way. Use `first_open` only for install sources (below).
- **Production only.** Closed-test numbers are a handful of people (round 1 D18): informational.
- **Register the custom dimensions first.** Explorations can filter on an event param only once it's registered (Google Analytics → Admin → Data display → Custom definitions; Firebase's own page now only links there), and registration doesn't apply to the past. Before production, register these event-scoped dimensions: `source`, `size`, `kind`, `cut`, `answer`, `entry`, `days_since_available`, `collection_id`, `event_id`, `milestone`, `reason`, `result`, `saved_by`, `target`. Register `ms_since_first_launch` and `length` as custom metrics.

Where the numbers live: Firebase console → Analytics (Dashboard, Retention, User acquisition, and **Explore** for funnels and cohorts). Play Console → Statistics, Ratings and Store performance. Crashlytics for stability.

## Round 3: the first session and where installs come from

| Criterion | How to read it |
|---|---|
| ≥ 80% of `first_launch` have `first_gem` | Explore → Funnel exploration, **closed** funnel: step 1 `first_launch`, step 2 `first_gem`. The step 2 completion rate is the number. N = step 1 users. |
| Median time to first gem under 60 s | The same funnel, with step 2 set to "Within 60 seconds" of step 1. The median is under 60 s when the within-60 s count is at least half of the plain step 2 count. For a closer look, the `ms_since_first_launch` metric's distribution in a free-form exploration. (The clock starts when a fresh install first comes to the screen; `first_launch` itself waits for consent, so the two can be a second or so apart.) |
| ≥ 50% finish their first canvas on day 0 | Closed funnel `first_launch` → `canvas_finished`, step 2 "Within 1 day". This is a 24-hour approximation of "the same local day". |
| Installs from shares (informational) | User acquisition → **First user source** = `share` (Firebase reads Play's install referrer for `first_open`). The medium splits it: `bundled`, `photo`, `streak`. The campaign: `timelapse`, `streak_card`. The content (T50) is the shared picture's id on a picture share. There's no custom event for this (eng O-E5). |
| Shared-picture opens (informational, T50) | `canvas_started` with `entry` = `share_link`, divided by first users whose first user source is `share` and whose medium is `bundled` (a picture share, which carries the picture's id as the campaign content). Only chat-style shares keep the link, so this is informational. |
| Feed shares (T51, informational) | `share_completed` with `cut` = feed (TikTok, Instagram or YouTube got the 7 s feed cut), divided by `share_completed` with `kind` = finished. Installs from those shares can't be told apart: feeds drop the link, so they arrive as organic installs. |
| Non-English installs (informational) | Play Console → Statistics → installs by country or language: the localized bucket's share of all installs. Store conversion per language: Play Console → Store performance → Store listing acquisition, by language (visitors → acquirers). |

## Round 4: where installs come from (T55, T56)

| Criterion | How to read it |
|---|---|
| Unknown under half among installs that finished a picture (T56, CEO O1) | For consented `first_launch` installs since T56's build: **named** = first user source other than direct/(not set) and other than `google-play / organic`; **organic** = `google-play / organic`, split by the install's `where_found` `answer`; **answered** = a `where_found` answer other than `skip`; **unknown** = neither named nor answered. The bar is over installs with a `canvas_finished` (the only ones asked); across all installs unknown is reported with no bar. On a tagged install the tag wins over a disagreeing answer; on organic or direct the answer is the channel. Answers are paid with a photo canvas, so some are taps for the reward; "A friend" also covers word of mouth. |
| T56 answers (informational) | `where_found` users by `answer`; `inventory_earned` with `source` = `where_found` counts the canvases paid. |
| T57's photo gate | The photo and bundled cohorts both leave out players with a `where_found` answer other than `skip` (a segment on the event), so the reward canvas and its nudge don't reach the gate (CEO O2). |
| Per channel: installs, first gem, first finish, day-2 return, shares (T55) | The channel readout below. |

### Channel readout (T55)

The links behind the named channels, and how to make one: [channel-links.md](channel-links.md). No custom attribution event: the channel is Play's install referrer, read by Firebase and Play Console (T46 eng O-E5).

**1. Installs per tagged channel: Play Console.** Store performance → Store listing acquisition, broken down by UTM source and campaign. It counts every install, players who declined analytics consent included, so tagged installs come from here, not from Firebase. Organic installs are a Play traffic source there too, but only Firebase can split them by T56's answer.

**2. The funnel: one saved exploration, "T55 channels".** Build it once in Firebase → Analytics → Explore and save it; after that the readout is opening it and setting the date range (consented players only). Its four tabs:

| Tab | Technique | Set up |
|---|---|---|
| Funnel | Funnel exploration, **closed** | Steps: `first_launch` → `first_gem` → `canvas_finished` → `share_completed`. Breakdown: First user source / medium, then First user campaign. Segment comparison: "photo" = users with `first_gem` `source` = photo, "bundled" = `source` = bundled or remote; in each, filter the `canvas_finished` step to the same `source`. Step 1 is installs by channel (there's no photo/bundled split before a gem); a closed funnel counts each player's first finish only. |
| Day 2 | Cohort exploration | Inclusion `first_launch`, return `day_played`, daily, breakdown First user source / medium. Read **Day 1**: a `day_played` on the next calendar day after the install, in the property's time zone (the same reading as round 1's day-1 retention). |
| Shares | Free form | Rows: `cut`, then `source`. Value: event count of `share_completed`. The `cut` = feed row is players' feed-cut shares (T51), set beside the organic · video installs of the same weeks: feed shares carry no link, so their installs can only show up there. |
| Answers | Free form | Rows: First user source / medium. Columns: `answer`. Value: users with `where_found`. |

**3. Buckets** (CEO O1; the bar is the "unknown under half" row above):

- **Named:** a first user source other than `google-play / organic` and other than direct/(not set). On a tagged install the tag wins over a disagreeing T56 answer.
- **Organic:** `google-play / organic`, split by the answer: video, community, friend, play_search, other, skip. Organic with no answer counts as unknown. "organic · video" is the clip-driven search ([channel-links.md](channel-links.md) → Clips).
- **Direct / (not set):** the answer is the channel; with no answer it's unknown.
- Answers are paid with a photo canvas, so some are taps for the reward. "A friend" also covers word of mouth, not only a friend's share link.

**4. Rules.** Counts under the floor of 100, rates above it, each with its N. Google signals stays **off** (Google Analytics → Admin → Data collection and modification → Data collection): with it on, GA4 thresholding hides the small rows a launch produces. `answer` and `cut` must be registered as custom dimensions before the window starts (the list above); registration doesn't apply to the past.

**What a readout looks like** (invented numbers, only to show the shape):

| Channel | Installs (Play Console) | `first_launch` | `first_gem` | First finish (photo / bundled) | Day 2 | Shares |
|---|---|---|---|---|---|---|
| tiktok / bio | 31 | 24 | 20 | 2 / 9 | 7 | 3 |
| reddit / r-diamondpainting-1024 | 18 | 15 | 14 | 3 / 6 | 6 | 2 |
| organic · video | — | 140 | 86% (121) | 27% / 18% (38 / 25 of 140) | 33% (46 of 140) | 12 |
| organic · no answer (unknown) | — | 212 | 80% (170) | 4% / 29% (9 / 61 of 212) | 27% (58 of 212) | 9 |
| direct / (not set), no answer (unknown) | — | 6 | 5 | 0 / 2 | 1 | 0 |
| Feed-cut shares (`share_completed` `cut` = feed) | | | | | | 17 of 41 finished shares |

Organic has no tag, so it has no Play Console column of its own. A row with 100 or more `first_launch` reads as rates; every other row as counts.

## Round 1: early production

| Criterion | How to read it |
|---|---|
| Day-1 retention ≥ 35%, day-7 ≥ 12% | Explore → Cohort exploration. Cohort inclusion: `first_launch`. Return criterion: any event, with `day_played` as a stricter second view ("came back and played"). Daily granularity; read day 1 and day 7. Firebase's Retention page uses `first_open` instead: use it only as a cross-check. |
| ≥ 10% of finished photo canvases get shared | `share_completed` with `source` = photo and `kind` = finished, divided by `canvas_finished` with `source` = photo (event counts). |
| Installs from `utm_source=share` (informational, D14) | The same as round 3's "installs from shares". |
| Rewarded-ad opt-in ≥ 20% of daily users | Per day: users with `rewarded_watched`, divided by active users. Average it over the 30 days. |
| Closed-test numbers (12 testers, 50% finish a Quick, 30% photo) | Informational only (D18). |
| Production gate (D18): crash-free users ≥ 99%, no unrecovered save-load failure | Crashlytics. How it's checked: [play-compliance.md](play-compliance.md) → Production gate. |

## Round 2: habits and content

| Criterion | How to read it |
|---|---|
| Reminder open rate ≥ 8% (switched off if under 3% after 30 days) | `reminder_opened` count divided by `reminder_shown` count, split by `reason` for interest. |
| D1 and D7 not below the pre-T35 level | The round 1 cohort, split by app version (installs on the T35 build and later, against earlier ones). Before/after is correlational: other changes shipped too. |
| Reminder opt-in ≥ 40% | `reminder_prompt_result` with `result` = granted, divided by `reminder_prompt_shown` (users). |
| Drops: ≥ 30% of daily players start that day's drop on its date | Per date: users with `canvas_started`, `days_since_available` = 0, divided by users with `day_played` that date. |
| Collections: ≥ 10% of starters complete within 30 days | Closed funnel: `canvas_started` with a `collection_id` → `collection_completed`, "Within 30 days". |
| Supply: the calendar stays ≥ 7 days ahead | The CI check (T44), not Analytics. |
| Weekly event: ≥ 15% of players active in the event week earn its keepsake | Users with `event_reward_unlocked` for that `event_id`, divided by users with `day_played` inside the event's window. |
| Store rating ≥ 4.3 after 50 ratings | Play Console → Ratings. |
| Feel: no regression in photo recognizability | By hand (founder plus 3 testers on the converter goldens); session length from Firebase is informational. |

## Streak (O5 targets and kill rules)

| Issue | Target | How to read it |
|---|---|---|
| A, celebration (#101) | Next-day return after a celebration beats next-day return after a plain finish | Two cohorts: inclusion `streak_celebration_shown`, against inclusion `canvas_finished` without a celebration that day. Return criterion `day_played` on day 1. **Kill:** 1-star reviews citing pressure, or a median session drop. |
| B, freezes and repair (#102) | Share of 7-day streaks kept alive by a freeze or a repair | `streak_day` with `length` ≥ 7 whose streak saw `streak_freeze_used` or `streak_repair_completed`, divided by all `streak_day` with `length` ≥ 7. Also read `streak_celebration_shown`'s `saved_by`. |
| C, widget (#103) | Widget adds per weekly active player | Users with `streak_widget_added`, divided by weekly active users. **Kill:** if it adds crashes or ANRs (Crashlytics, Play Console → Android vitals). |
| D, share card (#104) | Share rate at milestones | `streak_share_completed`, divided by `streak_celebration_shown` with `milestone` > 0. |

## Ads (production launch)

The production-launch checks (AdMob linked to the listing, app-ads.txt verified, non-zero earnings within 7 days) are a checklist, not a 30-day rate: [designs/ad-mediation.md](designs/ad-mediation.md) → Success Criteria and #74.

## Money: ad revenue and the purchase funnel (1.0.6)

**Ad revenue per player has no event of ours.** AdMob is the mediation platform (Unity bids through it), so linking the
AdMob app to Firebase makes the Mobile Ads SDK log `ad_impression` with its revenue (`value`, `currency`, `ad_source`,
`ad_format`) by itself, mediated bidding networks included. Never add an `OnPaidEventListener` that logs it too: every
impression would count twice. The link: AdMob → Apps → Gemmory → App settings → Link to Firebase, after turning on
impression-level ad revenue (AdMob → Settings). Like every event, it covers consented players only.

**The purchase funnel**, each step a count of events (Firebase → Analytics → Events, or a GA4 funnel exploration):

| Step | Event | Params |
|---|---|---|
| Saw the paywall | `paywall_shown` | `source`: `gallery`, `membership`, `rewarded_picture`, `rewarded_photo`, `rewarded_colors`, `rewarded_fills`, `streak_repair`, `ads_reminder` (1.0.9) |
| Opened Play's sheet | `purchase_started` | `product`: `vip_weekly`, `vip_yearly`, `remove_ads`; `source` (1.0.9): `paywall` or `ads_reminder` |
| Closed it without buying | `purchase_cancelled` | `product`, `source` |
| Play couldn't finish it (1.0.9) | `purchase_failed` | `product`, `source` |
| Bought | `vip_purchased` (`period`) / `remove_ads_purchased` | `source` (1.0.9): where it was started; `unknown` when it settled after the process that started it was gone |

Read it as rates: started ÷ shown is the paywall's pull (prices, copy), bought ÷ started is Play's checkout. Which
`source` converts best says where VIP belongs. Firebase's own `in_app_purchase` carries the price; ours carry the step.

**Key events for paid ads.** In Firebase → Analytics → Key events, mark `vip_purchased`, `remove_ads_purchased`,
`in_app_purchase` and `ad_impression` (counting once per event), so a Google Ads app campaign linked to Firebase can
bid for players who pay, not only for installs.

## Ad spots and play effort (1.0.7)

ad-spots.md added four ad spots, and the analytics audit (`docs/designs/analytics-audit-1.0.7.md`, decision D22) added
a few play numbers. Register before 1.0.7 ships: event-scoped custom dimension `placement`; metrics `play_ms`,
`sittings`, `days_open` and `amount`; user-scoped dimension `tier`. Registration doesn't apply backwards. Then check
each in DebugView (Checking that the events arrive, below).

**Take-up per spot**, a GA4 funnel broken down by `placement` (`completion_bonus`, `daily_chest`, `double_wheel`,
`rewarded_interstitial`, and the older `locked_picture`, `photo_canvas`, `colors`, `inventory_fills`, `streak_repair`):

| Step | Event | Meaning |
|---|---|---|
| Saw it | `rewarded_offer_seen` | fully faded in and at least half visible, once per offer moment; for `rewarded_interstitial`, its intro showed |
| Tapped it | `rewarded_offered` | a spot's button tapped, a rewarded sheet opened, or the intro's video started |
| Got the reward | `rewarded_watched` | watched to the reward |
| No video | `rewarded_unavailable` (`reason`) | nothing to play at the tap |

Revenue per spot comes from AdMob by ad unit (each spot has its own), never from our events.

**Judging a spot** (CEO D5, design D6): by organic ad revenue per daily active player with the spot on and off. Turn a
spot off by archiving its AdMob unit, for at least 7 days. Ignore the first 2 days of each window, and read the fills
players hold (`inventory_earned` minus `inventory_spent`, `amount`) alongside, since fills stored while it was on carry
over. The read on about 2026-12-24 will most likely give counts only and a "keep going". Day-7 retention is judged
only once both cohorts reach 100 players.

**Share guardrail** (design D21): `share_tapped` per fresh completion (`canvas_finished`), the week before 1.0.7 against
the weeks after. If it drops clearly, the completion bonus is the first suspect: archive its unit.

**Effort to finish:** `canvas_finished` carries `play_ms` (active play time), `sittings` (sessions that saved a gem;
absent for pictures started before 1.0.7) and `days_open` (days since it was made). Average them by `size` in a
free-form exploration. **`tier`** (user property: `free`, `remove_ads`, `vip`, set after consent) splits any report by
plan.

## iOS: the platform split and the after-launch bars

Plan `docs/designs/gemmory-ios.md` (eng D18, D26, R3-6). iOS sends the same events with the same params into the same Firebase project, as its own app.

**The platform split.**
- **Every rate is read per platform.** In Explore, add **Platform** (or the iOS app's data stream) as the first breakdown or a segment comparison. Never pool Android and iOS into one rate: they differ in consent, attribution and store, so a pooled number hides both.
- **The floor of 100 applies per platform.** Below 100 consented iOS players, write iOS as counts, even when Android reads as rates. Localized markets are pooled per platform, as above.
- **Consent works the same way.** iOS Analytics starts only after UMP consent where UMP shows, exactly as on Android; the ATT answer gates ads, not Analytics.
- **The launch funnel is the same** (T65 PR 7): iOS logs `first_launch` once on a fresh install after the launch's consent has settled, and `first_gem` once, with the same params. Fresh means nothing of a played install is on the phone (a canvas, the achievements, the streak or the backed-up marker), so an iCloud restore or a Quick Start transfer isn't fresh; the funnel's own file is kept out of backup, as Android's. The cohort denominators stay `first_launch`, split by platform. T56's question is asked on iOS under the same rules, its search answer reading "Searching the App Store" (`answer` stays `play_search`, so read it as "store search" on iOS).
- **Play Console's iOS counterpart is App Store Connect → App Analytics** (first-time downloads, sources, campaigns, retention) and Ratings and Reviews. Its usage numbers count only people who share analytics with developers (an opt-in in iOS), so they are lower than the true totals; downloads count everyone.
- **Where installs come from (round 4) has no Firebase channel on iOS.** There is no install referrer: an iOS install's first user source is the App Store or (direct). Tagged channels are read from App Store Connect → App Analytics → Sources → Campaigns, per campaign link ([channel-links.md](channel-links.md) → iOS), in aggregate only, never linked to a funnel. T56's answer still splits the untagged installs, as for Android's organic bucket. Fresh-install shared-picture opens (T50) don't exist on iOS (CEO D7): skip that row.
- **TestFlight reads before launch** (Stages 2 and 4): the tester floor (≥ 10) counts App Store Connect TestFlight testers with at least one session; finish and share rates use consented testers and need ≥ 10 of them; crash-free uses Crashlytics, which counts everyone. These are signals, not significance.

**The after-launch bars** (first 30 days of the App Store release; eng D18, amended by D26). Both compare iOS with Android's own 30-day production readout, the one this doc produces; the plan records Android's numbers when that readout meets round 1.

| Bar | How to read it |
|---|---|
| iOS D7 retention ≥ Android's D7 minus 3 points | The round 1 cohort exploration (inclusion `first_launch`, return any event, day 7), split by platform. Android's D7 is its readout's number, not a live one. |
| iOS ARPDAU ≥ 1.0× Android's | Revenue per daily user over the same 30 days, computed the same way on both platforms: ad earnings (AdMob, per app, Unity included through mediation) plus store proceeds (Play Console → Earnings; App Store Connect → Sales and Trends → Proceeds), divided by the summed daily active users (Firebase, per platform). **On iOS the denominator leaves out users whose only entitlement is family-shared**: users whose purchases carry `entitlement_source` = family and who bought nothing themselves (D26). Read only with **≥ 100 iOS daily users**; below that, keep collecting until day 60. |

- Register `entitlement_source` as a custom dimension before the App Store release; registration doesn't apply to the past.
- **Pause rule:** if iOS misses either bar after 60 days, iOS-only work stops and the shared UI stays.

## In-app updates (1.0.10)

| Step | Event | Params |
|---|---|---|
| Play's update was asked for | `update_prompted` | `kind`: `immediate` (below the catalog's `minAndroidVersionCode`, full screen) or `flexible` (the weekly sheet) |
| The player backed out | `update_declined` | `kind`; a declined `immediate` closes the app |

`kind` is a registered dimension already. Read a forced update as reach: after setting the minimum (README → Forcing an
update), Analytics → Tech details → App version should show the old versions' active users falling within a few days.

## Rate, Share and How to play in Settings (#210, #211)

| Step | Event or source |
|---|---|
| Settings → Rate Gemmory tapped (the store page opens) | `rate_app_tapped`; ratings themselves are in Play Console → Ratings |
| Settings → Share Gemmory tapped (the share sheet opens) | `share_app_tapped` |
| An install from that share | first user source `invite`, campaign `settings` (Firebase), and Play Console's acquisition report |
| How to play opened (#211) | `how_to_play_opened` |
| Show tips again (#211) | `tips_reset` |

Read taps against Settings visits; installs from `invite` against `share` (picture shares) to see which spreads the app.

## Checking that the events arrive

A fresh install of the `perf` build built with `-Pgemmory.firebaseInPerf=true`, with DebugView on (README → debug build switches), should show, in order: `first_launch` → `canvas_started` → `first_gem` → `day_played` → `canvas_finished` → `share_tapped` → `share_completed`. A second launch, an upgrade or a restored phone shows neither `first_launch` nor `first_gem`. The T46 PR (#133) has the first run of this check.

## The "Don't want ads?" sheet (1.0.9)

ads-reminder.md (office hours, eng and design reviews). Once a day after a pop-up ad that really played, Free players see
two offers: Remove pop-up ads (Play's one-time purchase, straight from the sheet) and See VIP (the paywall).

| Step | Event | Params |
|---|---|---|
| The sheet showed | `ads_reminder_seen` | `rows`: `both` or `vip_only` |
| Closed without buying | `ads_reminder_closed` | `how`: `not_now`, `dismiss` (swipe, scrim or back), `after_failed`, `after_pending`, `left` |
| VIP row | `paywall_shown` | `source` = `ads_reminder`; a VIP bought there carries `source` = `ads_reminder` |
| Remove-ads row | `purchase_started` → `remove_ads_purchased` / `purchase_cancelled` / `purchase_failed` | `source` = `ads_reminder` |

`source`, `rows` and `how` are event-scoped custom dimensions (registered 2026-12-02; before that none was, so
nothing filters on them earlier). **Success line** (eng D5): 30 days after 1.0.9 reaches production, at least 3 `vip_purchased` or
`remove_ads_purchased` with `source` = `ads_reminder` shows the route works; keep the sheet if total purchases per player
who saw a pop-up ad (`interstitial_shown` + `rewarded_offered` with placement `rewarded_interstitial`, which includes
failed starts) don't fall against the 30 days before, and reviews citing ads or nagging don't rise. Check the counts
against Play Console orders (consented players only, so a lower bound). With under 100 weekly players this can't prove
extra sales, only that the sheet works and doesn't hurt.


## Ad moments: new pop-up ad rules (ad-moments.md)

From the release carrying ad-moments, a pop-up ad (interstitial, or the rewarded interstitial's intro) may follow the
first finish, in the first session too; Back from a canvas at half done or more with a gem placed that visit offers
only the intro (never a plain interstitial); 3 minutes apart, no daily cap. The signed catalog's `"adRules": "classic"` puts the old rules back (README → Ad rules
switch).

| Question | Event | Params |
|---|---|---|
| Where players leave a canvas | `canvas_left` | `source`, `size`, `progress` = `0` \| `1_24` \| `25_49` \| `50_74` \| `75_99` (every Back from an unfinished canvas: swipe-away and process death aren't seen) |
| A pop-up ad showed | `interstitial_shown`; for the intro `rewarded_offer_seen` → `rewarded_offered` → `rewarded_watched` (placement `rewarded_interstitial`) | `moment` = `fresh_completion` \| `leave_canvas` \| `halfway` \| `canvas_open` (the last two from 1.1.2, ad-placements.md), `rules` = `new` \| `classic` |
| The gallery banner loaded (1.1.2) | `banner_shown` (placement `banner`), once per gallery visit; its revenue is in AdMob by unit (`gallery_banner`) | — |
| A moment passed without one | `interstitial_blocked` | `moment`, `rules`, `rule` = the policy's reason (`too_soon`, `after_rewarded`, `no_gem`, `below_half`, `sharing`, `bonus_watched`, `ads_removed`; `halfway` and `canvas_open` add `first_session`; classic adds `first_session`, `before_second_finish`, `daily_cap`), the return's other interruption (`reminder_ask`, `review`, `collection_reward`), `not_loaded` (allowed, nothing loaded: no fill, or the preload never ran), or `cancelled` (allowed, then a purchase or another screen came first). The interruption reasons only when the rules would have allowed the ad |

**Register** `moment`, `rule`, `rules` and `progress` as event-scoped custom dimensions in GA4 on the release day;
nothing filters on them before that.

**Baseline** (C4): before the release, write down the 14 days before it here: AdMob interstitial plus
rewarded-interstitial impressions, ad revenue per daily active player, D1 retention, `canvas_finished` per player and
`app_remove` per new player. (The 3 pop-up impressions in the design doc are 30 days.)

**The 2-week read** (C4), against that baseline, consented GA4 plus AdMob:
- **Roll back** (`./gradlew :shared:setAdRules -PadRules=classic`) if D1 retention falls more than 4 points,
  finishes per player fall more than 15%, or `app_remove` per new player rises more than 15%.
- **Success** if pop-up impressions (AdMob interstitial plus rewarded interstitial, the intro sheets counted apart)
  are 10x or more and ad revenue per daily active player is up 50% or more.
- Read the intro's skips (`rewarded_offer_seen` without `rewarded_offered`) apart from its videos, and split by
  country: one country's mix can move revenue alone. Under 100 players in either window, call it inconclusive.

## Ad placements (1.1.2, ad-placements.md)

1.1.2 adds three pop-up and banner placements, each behind the signed catalog's `adsOff` switch: the halfway break
(`halfway`), the interstitial before reopening a started canvas (`canvas_open`) and the gallery banner (`banner`). It
also changes three existing things with no switch: the plain interstitial comes first after a fresh finish (F1), the
completion bonus starts at the 1st finish (F2), and the bonus and intro videos pay a surprise gift (#4).

**When:** 2026-12-25. 1.1.2 went live for all of production on 2026-12-11, and the read needs 14 full days after it.

**Three windows:**

| Window | Days | What it is |
|---|---|---|
| A, the C4 baseline | 2026-11-22 to 2026-12-05 | Before 1.1.1 (ad moments). The figures go into the Ad moments section above; it was never written. |
| B, before 1.1.2 | 2026-12-06 to 2026-12-10 (5 days) | 1.1.1's rules. 1.1.1 was live for only 5 days before 1.1.2, so B is short: compare rates per player, not totals. |
| C, after 1.1.2 | 2026-12-11 to 2026-12-24 | 1.1.2 |

B against C judges 1.1.2 alone, but B's 5 days make it a weak read: under 100 players in B, skip it. A against C shows
the two ad releases together. It also stands in for ad moments' own C4 read, which was due around 2026-12-20: 1.1.2
shipped before 1.1.1 had 14 days alone, so that read can no longer be made by itself.

For each window, write down the C4 figures: AdMob interstitial plus rewarded-interstitial impressions, ad revenue per
daily active player, D1 retention, `canvas_finished` per player and `app_remove` per new player. Add the per-unit
lines below for B and C.

**Per placement:**

| Placement | Shown | Didn't show | Money (AdMob, by unit) |
|---|---|---|---|
| Halfway break | `interstitial_shown` with `moment` = `halfway` | `interstitial_blocked` with `moment` = `halfway`, by `rule` | `halfway`: impressions, eCPM, match rate, show rate |
| Canvas-open | `interstitial_shown` with `moment` = `canvas_open` | `interstitial_blocked` with `moment` = `canvas_open`, by `rule` | `canvas_open`: the same |
| Gallery banner | `banner_shown`, per daily active player | (no event) | `gallery_banner`: impressions, eCPM, match rate, Unity's share |
| F1, interstitial after a finish | `interstitial_shown` with `moment` = `fresh_completion` | `interstitial_blocked` with `moment` = `fresh_completion` | the plain interstitial unit (2 shown out of 269 requests in the 30 days to 2026-12-10) |
| #1 and #4, rewarded videos | `rewarded_watched` per daily active player, by `placement` | `rewarded_offered` without `rewarded_watched` | the rewarded units (`completion_bonus`, `daily_chest`, `double_wheel` and the first rewarded unit) |

Also compare `canvas_left` with `progress` = `50_74` and `75_99` in B and C: more players leaving a half-done canvas in
C points at the halfway break.

**Switch off a placement** (C against B, the C4 thresholds): if D1 retention falls more than 4 points, finishes per
player fall more than 15%, or `app_remove` per new player rises more than 15%. Start with the halfway break, read
another week, and only then switch off the next one:

```sh
./gradlew :shared:setAdsOff -PadsOff=halfway                    # the halfway break only
./gradlew :shared:setAdsOff -PadsOff=halfway,canvas_open,banner # all three
./gradlew :shared:setAdsOff -PadsOff=none                       # all three back on
```

Each re-signs the catalog; commit `pictures/v1/` and open a PR (README → Ad placements switch). Phones switch at their
next daily catalog check. `setAdRules -PadRules=classic` (Ad moments, above) also switches all three off, and goes
back to the rules from before ad moments too. F1, F2, #1 and #4 have no switch; they need a release to undo.

**Worked:** 1.1.2 set no number of its own, so use C4's: ad revenue per daily active player up 50% or more in C
against B, with no switch-off threshold crossed. Rewarded videos made 97% of the money before 1.1.2, so read their
revenue apart from the new units: a gain from new units that came out of rewarded revenue is no gain.

Consented GA4 is a lower bound (Before you read a number). Under 100 players in either window, call it inconclusive
and write the counts. `moment`, `rule`, `rules` and `progress` must be registered as GA4 custom dimensions before any
of these filters work, and registration doesn't apply to the past.
