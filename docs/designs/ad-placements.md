# Ad placements (1.1.2, 2026-12-10)

More ad revenue per player, within AdMob and Play policy. This follows the 2026-12-10 review of the numbers. In 30 days the
app earned $15.36 from 460 impressions, and 97% of it came from rewarded videos. Two things lost money:

- the plain interstitial almost never showed: 2 shown out of 269 requests;
- the rewarded interstitial's intro was skipped about 85% of the time.

The founder chose five changes, all in 1.1.2. Each new placement sits behind the signed catalog's `adsOff` switch.
The ad-moments rules (ad-moments.md) still apply to everything else.

| # | Change | Where |
|---|---|---|
| F1 | **Plain interstitial first after a fresh finish.** On leaving a fresh completion under the new rules, the plain interstitial shows when one is loaded; the intro is the fallback. Leaving a half-done canvas still offers only the intro (review D1). Classic rules keep the intro first. | `Interstitials.check` |
| F2 | **Completion bonus from the 1st finish** (was the 2nd, DR-D3). | `SpotRules.BONUS_FROM_FINISH` |
| 1 | **Fewer lost rewarded videos.** The load wait is 10 s (was 5 s). The rewarded video reloads right after it shows or fails to show, and preloads on every gallery visit, so a tap rarely finds none. | `RewardedRules.LOAD_TIMEOUT_MS`, `AdMobGateway.showRewarded`, `MainActivity` |
| 2 | **Canvas-open interstitial.** Opening an already started, unfinished picture from its gallery tile shows the `canvas_open` interstitial first, then the canvas. Rules: at most once a session, never in the first session, never from a reminder, widget, share link or the Today card, under the 3-min gap and the 2-min rewarded quiet, and never for VIP or Remove ads. | `Interstitials.beforeStartedCanvas` |
| 3 | **Halfway break.** The gem that takes a sheet across 50% opens a "A short break" card ("Nice work. An ad plays next, then you're back to your gems." / Continue), and Continue plays the high-floor `halfway` interstitial. When 50% can't show one (not loaded, too soon), the gem across 75% asks again. At most one break per visit and one per sheet per process: "max 1/2 per sheet" (founder). The card ignores input for 500 ms, so a tap already in flight never starts an ad. Same session and gap rules as #2. | `HalfwayBreak` (shared), `AdBreak`/`HalfwayBreakSheet` (composeApp), `Interstitials.halfwayDue/playHalfway` |
| 4 | **Surprise gifts.** The completion bonus and the intro's video pay one roll of the bonus wheel instead of 1 fill: 2 fills 45%, 3 fills 20%, a picture unlock 20%, a photo canvas 15%. Today's gift is richer too: 2 fills 40%, 3 fills 30%, photo canvas 15%, unlock 15% (was 1/2 fills, 10, 5). Copy: "Watch a video: surprise gift", "A short video for a surprise gift". | `BonusPrize`, `GiftPrize`, `Inventory.openBonus/bonusGift` |
| 5 | **Gallery banner.** A large anchored adaptive banner under the gallery, for Free players only. It takes no space until an ad loads, then sits below everything with an 8 dp gap, never over a tile or the floating button. It is destroyed with the gallery, so nothing of it runs during play. | `GalleryBanner` (androidApp), `GalleryScreen`'s `banner` slot |

## Rules that change

- AGENTS.md "No ads during play" becomes: no ad on a tap during play. The only ad during play is the halfway break,
  behind its own card.
- Nothing ad-related loads while a canvas is open. The halfway and canvas-open interstitials load on the gallery, like
  the others, and the canvas drops their wants (`onCanvasOpened`).

## Units and mediation

Created in AdMob on 2026-12-10 and committed in `gradle.properties`. `:shared:validateReleaseAdIds` checks them.

| Unit | Format | ID | Mediation |
|---|---|---|---|
| `halfway` | Interstitial, Google-optimized high floor | `ca-app-pub-5739296020070844/7977237830` | Interstitial group, Unity bidding (`Interstitial_Android`) |
| `canvas_open` | Interstitial | `ca-app-pub-5739296020070844/5351074494` | Interstitial group, Unity bidding (`Interstitial_Android`) |
| `gallery_banner` | Banner | `ca-app-pub-5739296020070844/9593892630` | AdMob only. A Banner group with Unity bidding waits for a `Banner_Android` placement in the Unity dashboard (founder signs in) |

Debug and perf builds use Google's test interstitial and adaptive banner units.

## Switches

`"adsOff": ["halfway", "canvas_open", "banner"]` in the signed catalog turns any of them off at the next daily catalog
check (`./gradlew :shared:setAdsOff -PadsOff=…`, README). `"adRules": "classic"` turns all three off. F1, F2, #1 and
#4 have no switch: they change existing placements.

## Measuring

- `interstitial_shown` and `interstitial_blocked` carry `moment=halfway` or `moment=canvas_open`. The rules are
  `first_session`, `too_soon`, `after_rewarded`, `not_loaded` and `cancelled`.
- `banner_shown` fires once per gallery visit, when the banner loads. Banner revenue is in AdMob, by unit.
- The C4 read in reading-first-30-days.md applies unchanged. A rise in `app_remove` per new player or a drop in D1 is
  the signal to switch a placement off. Start with the halfway break.
