# Marketing plan: paid installs on a small budget

Written 2026-12-03. Budget: **at most 20 RON a day** (about €4, or 600 RON a month). This file is the plan for paid
Google ads. The other marketing docs feed into it:

| Doc | What it gives this plan |
|---|---|
| [ad-ideas.md](ad-ideas.md) | The ad research, the ranked shortlist and the policy guardrails (AI label, no false claims) |
| [production-round-1.md](production-round-1.md) | The shot list behind the rendered ads |
| [growth-store-and-creators.md](growth-store-and-creators.md) | Free growth: the store page (search terms, video) and micro-creators |
| [../channel-links.md](../channel-links.md) | The tagged link rule for every channel |
| `~/BrewingBytes/gemmory-ads/out/` (local Remotion project) | The 7 rendered ads, all 9:16, 15–20 s |

## 1. What the numbers say

### The first campaign: Gemmory-1 (ended)

Google Ads, App campaign, 20 RON a day, aimed at **all countries**, optimizing for installs.

| Last 7 days (Nov 26 – Dec 2) | Value |
|---|---|
| Cost | 161.95 RON |
| Installs (conversions) | 713 |
| Cost per install | **0.23 RON** (about 5 US cents) |
| Impressions / clicks | 74,104 / 3,896 (CTR 5.3%) |

Installs that cheap mean Google spent the money where installs cost least. That is also where players earn least.

### Who came, and what they earned (GA4, Nov 5 – Dec 2)

GA4 only counts players who accepted analytics, so these are lower bounds. The order of the countries is still clear.

- **497 active players.** The top countries were India 40, US 38, Iran 21, Germany 20, Iraq 20, France 19, Algeria 17,
  Romania 14, Pakistan 13, Ukraine 13, Brazil 12, Indonesia 12, Netherlands 12. In all, 103 countries.
- **Total revenue: $10.84** for the period, from ads and purchases together.

### Ad revenue (AdMob mediation report, last 30 days)

| Country | Ad revenue | eCPM | Ad impressions |
|---|---|---|---|
| Netherlands | $3.81 (AdMob $3.20 + Unity $0.61) | $33 / $13 | 364 requests |
| United States | $2.33 | one high-value impression | 15 requests |
| Germany | $0.28 | $92 | 14 requests |
| India | $0.21 | $7–10 | 119 requests |
| Everyone else | under $0.05 each | $2–22 | — |
| **Total** | **$6.92** | $26 average | **263 impressions** |

The rest of the $10.84, about **$3.90, came from purchases**, all of it from the Netherlands.

### What this means

1. **Ads inside Gemmory earn little wherever the player lives.** There are no ads on the canvas, and interstitials
   show only after the completion screen. That's by design, so a free player sees very few ads: 263 impressions from
   about 500 players in a month. The money comes from **VIP and Remove ads**.
2. **So we pay for players who might buy.** Look for countries where people pay for apps, and where Play converts
   €0.99/week, €19.99/year and €2.99 at full value. That means Western Europe, the Nordics, the UK, Ireland and North
   America. Two players in the Netherlands earned more than the 400+ players from India, Iran, Iraq, Algeria and
   Pakistan.
3. **Worldwide installs at 0.23 RON were wasted.** They brought ranking noise and almost no revenue. Don't run
   all-countries again.

## 2. The plan

### Modify or replace Gemmory-1?

**Make a new campaign and leave Gemmory-1 ended.** Don't delete it, because its history is the only comparison we
have, and an ended campaign costs nothing.

A fresh campaign is better than editing the old one:
- Gemmory-1's learning is tuned to the cheapest installs in the world. Shrinking its locations restarts the learning
  anyway, and the reports would blur two different campaigns.
- A new name makes the reports readable: before and after.

### Campaign: `Gemmory-T1-installs`

| Setting | Value | Why |
|---|---|---|
| Type | App promotion → App installs, Android, `com.brewingbytes.gemmory` | |
| Goal | **Install volume**, optimizing for first opens (the Firebase `first_open` import) | Optimizing for purchases or another in-app action needs about 10 of those a day. At this budget we get a few a month. |
| Budget | **20 RON a day** | The ceiling |
| Bid | No target CPI for the first 7 days. Then set the target to the observed cost per install. | A low target at the start stops delivery. |
| Locations | **Tier A (start):** United States, United Kingdom, Ireland, Germany, Austria, Switzerland, Netherlands, Belgium, Luxembourg, Denmark, Sweden, Norway, Finland, Canada, Australia, New Zealand | Countries that pay full price and have high ad eCPMs. The app speaks English, German and French, and Nordic players use English. |
| Location option | **Presence:** "people in or regularly in your targeted locations" | The default, "or interested in", lets clicks in from anywhere |
| Languages | All languages | Language targeting in App campaigns barely narrows anything. The countries do the work. |
| Excluded locations | None needed: the list is an allow-list | |
| Ad rotation | Google's own | |

**Keep France, Italy, Spain, Poland, Portugal and Romania out at the start.** They're cheaper, so a small budget
drains into them first, the same way Gemmory-1 drained into India. Add them in a second campaign only once Tier A has
a stable cost per install and Tier A players are buying (see section 4).

**What to expect (assumptions, check after week 1):**
- Cost per install in Tier A for a casual puzzle game is likely **2–6 RON**, so about **3–10 installs a day**, or
  roughly 100–300 a month.
- At 1–2% of players buying VIP or Remove ads, that's a handful of buyers a month.
- **This won't pay for itself yet.** The goals are to learn which countries and which ads bring buyers, and to get
  steady installs from the right markets, which helps Play ranking (growth doc, #1).

### Ads (assets)

We have **7 rendered ads**, all portrait 9:16. Upload these:

| Ad | Use | Until |
|---|---|---|
| ad1-pet (Your pet, in gems) | **Yes**: the core idea | always |
| ad2-photo-in-canvas-out | **Yes** | always |
| ad3-trip-sunset | **Yes** (AI label in the first 3 s) | always |
| ad4-perfect-fill (mandala) | **Yes**: the control ad | always |
| ad7-epic | **Yes** | always |
| ad5-advent | **Yes, seasonal** | **remove Dec 24** |
| ad6-christmas-photo | **Yes, seasonal** (AI label) | **remove Dec 26** |

**Still to make:**
1. **Landscape (16:9) and square (1:1) cuts** of ad1, ad2 and ad4. With only 9:16, Google can't use most YouTube and
   Display inventory, so the ads miss many placements and cost more. In Remotion this is a new composition size with
   the same scenes: the canvas centered, captions moved.
2. **4 images**: the 3 promo PNGs in `promo/` (1920×1080) plus one 1200×1200 before/after of the cat.

**Headlines** (30 characters max, English):

| Headline | Chars |
|---|---|
| Your photos, as gem paintings | 29 |
| Diamond painting, one tap | 25 |
| Turn your pet into gem art | 26 |
| Color by number, with gems | 26 |
| Watch your photo sparkle | 24 |

**Descriptions** (90 characters max):

| Description | Chars |
|---|---|
| Pick any photo and fill it gem by gem. Calm, no timer, no rush. | 63 |
| Diamond painting on your phone, with a sparkle time-lapse to share when you finish. | 83 |
| Your photos stay on your phone. Relax, tap, and watch the picture come alive. | 77 |
| Like color by number, but with sparkling gems. Free on Google Play. | 67 |
| New pictures added often, or turn your own photos into gem art. | 63 |

Before upload, check that every claim is true in the live build that day (ad-ideas.md, "Before any spend").

## 3. Tracking

- **Installs and cost:** Google Ads → campaign → Locations (sort by cost per conversion).
- **Do they play and pay?** GA4 → Reports → User acquisition, first user source `google-ads`. Add Country as the
  second dimension, then look at: engaged sessions per player, `picture_completed`, `paywall_shown` →
  `purchase`/`in_app_purchase`, and total revenue. Consented players only (`docs/reading-first-30-days.md`).
- **Money:** AdMob → Reports → Mediation, by Country. Play Console → Monetize → Financial reports for purchases.
- **Purchases as a Google Ads goal (later):** import `in_app_purchase` from Firebase as a *secondary* conversion now,
  so Ads records purchases from day 1 without bidding on them yet.

## 4. Decisions, week by week

| When | Look at | Do |
|---|---|---|
| Day 1 | The campaign spends and the ads are approved | Fix any disapproved ad. Leave budget and bid alone. |
| Day 7 | Cost per install by country | Set the target CPI to the observed average. Remove any country costing over 2× the average with no `picture_completed`. |
| Day 14 | Asset ratings (Low / Good / Best) | Replace "Low" ads with new hooks for the best ad (the iteration rule in ad-ideas.md) |
| Day 30 | Revenue per paid install by country (GA4 + AdMob + Play) | If Tier A brings buyers: keep it, and try Tier B (FR, IT, ES, PL, PT, RO) as its **own** 10 RON/day campaign, split from the same 20 RON. If not: stop paid ads, put the 600 RON into creators (growth doc #4) and fix whatever the data shows (paywall, D7 retention). |

**Stop rules:**
- If cost per install in Tier A stays over **8 RON** after day 7, pause and rethink the ads before spending more.
- No budget changes in the first 3 days: each change restarts the learning.

## 5. Status (2026-12-03)

- **`Gemmory-T1-installs` is a saved draft in Google Ads, not published.** It has:
  - the 16 Tier A countries, set to people actually in them;
  - 9 languages: English, German, Dutch, French, Swedish, Danish, Norwegian, Finnish, Italian;
  - install volume, no target cost per install, 20 RON a day;
  - the 5 headlines and 5 descriptions above;
  - the 7 YouTube ads. Google already counts portrait and landscape among them and asks only for **square** videos for an "Excellent" rating.

  Google's own estimate of a typical install cost for these countries is **4.70 RON**.
- **Square and landscape cuts** of ad1, ad2, ad3, ad4 and ad7 are in `~/BrewingBytes/gemmory-ads/out/square/` and
  `out/wide/`: the portrait ad in the center of a blurred, enlarged copy of itself. Upload the square ones to YouTube
  (unlisted) and add them to the ad group.
- **Before publishing:** add a Play payout method, the Ireland tax info and the 15% service fee enrollment in Play
  Console → Manage account → Payments profile. Without a payout method, Play holds the money. Without the 15%
  enrollment, Remove ads pays a 30% fee.

## 6. Free work alongside the paid ads

From `growth-store-and-creators.md`:
1. **Short description with "color by number"** in each language. It costs nothing and multiplies what the paid ads
   bring in, because a better store page turns more ad clicks into installs.
2. **Store listing video:** ad4 or ad1 on the Gemmory YouTube channel → Main store listing → Video.
3. **Micro-creators** (5k–50k followers): a free Remove ads promo code each, and their own `creator-<handle>` link.
