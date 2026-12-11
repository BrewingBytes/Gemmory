package com.brewingbytes.gemmory.telemetry

import com.brewingbytes.gemmory.converter.ColorChoice
import com.brewingbytes.gemmory.converter.GridSpec
import com.brewingbytes.gemmory.policy.AdMoment
import com.brewingbytes.gemmory.policy.AdRules
import com.brewingbytes.gemmory.policy.ConsentModeV2
import com.brewingbytes.gemmory.policy.EarnSource
import com.brewingbytes.gemmory.policy.Entitlements
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.LoadFailure
import com.brewingbytes.gemmory.policy.ReminderReason
import com.brewingbytes.gemmory.policy.RewardType
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import kotlin.concurrent.Volatile

/**
 * One Firebase Analytics event (design doc → Analytics). Params are kinds, sizes and counts only: no titles, ids or
 * photo data. The one exception is content ids (T37/T38): a catalog collection's or weekly event's id
 * (`collection_id`, `event_id`), which names our own published content, never the player or their photos. Values are strings, or numbers (Long) where Analytics
 * should sum or average them.
 */
data class AnalyticsEvent(val name: String, val params: Map<String, Any> = emptyMap()) {
    companion object {
        /**
         * [colors]: a photo canvas's color choice on Preview (#29); pictures have none. [entry]: where it was opened
         * from (T36); [daysSinceAvailable]: local days since a dated drop's date, 0 on the day (T36); [collectionId]:
         * the newest catalog collection listing the picture (T37), a content id; [eventId]: the newest weekly event
         * listing it (T38), a content id; [mystery]: a mystery picture (T43), `mystery=true`; the param is absent otherwise.
         */
        fun canvasStarted(
            ref: CanvasRef,
            width: Int,
            height: Int,
            colors: ColorChoice? = null,
            entry: CanvasEntry = CanvasEntry.GALLERY,
            daysSinceAvailable: Long? = null,
            collectionId: String? = null,
            eventId: String? = null,
            mystery: Boolean = false,
        ) = AnalyticsEvent(
            "canvas_started",
            canvas(ref, width, height) + colors(colors) + opened(entry, daysSinceAvailable) + collection(collectionId) + event(eventId) +
                (if (mystery) mapOf(MYSTERY to "true") else emptyMap()),
        )

        /** [effort] (1.0.7, analytics audit D22): how long and over how many sittings the picture took. */
        fun canvasFinished(
            ref: CanvasRef,
            width: Int,
            height: Int,
            entry: CanvasEntry = CanvasEntry.GALLERY,
            daysSinceAvailable: Long? = null,
            collectionId: String? = null,
            eventId: String? = null,
            effort: FinishEffort? = null,
        ) = AnalyticsEvent(
            "canvas_finished",
            canvas(ref, width, height) + opened(entry, daysSinceAvailable) + collection(collectionId) + event(eventId) + effort(effort),
        )

        /** Every member of a collection is finished (T37): its keepsake and token are earned. A content id. */
        fun collectionCompleted(collectionId: String) = AnalyticsEvent("collection_completed", mapOf(COLLECTION_ID to collectionId))

        /**
         * A weekly event's keepsake was earned (T38): [finishedInWindow] of its members first finished inside its
         * window (3 or more). A content id.
         */
        fun eventRewardUnlocked(eventId: String, finishedInWindow: Int) =
            AnalyticsEvent("event_reward_unlocked", mapOf(EVENT_ID to eventId, "finished_in_window" to finishedInWindow.toLong()))

        /** The first gem placed on a local day, on any canvas (T36, eng D13): one a day, no ids. */
        fun dayPlayed(entry: CanvasEntry) = AnalyticsEvent("day_played", mapOf(ENTRY to entry.param))

        /**
         * A fresh install's first launch (T46, CEO O5), logged once consent has settled: the launch funnel's denominator,
         * not Firebase's own `first_open` (which a restored phone fires again).
         */
        val firstLaunch = AnalyticsEvent("first_launch")

        /**
         * A fresh install's first gem (T46), once: [msSinceFirstLaunch] since its first launch came to the screen, the
         * canvas's [source][source] and where it was opened from ([entry]). No ids.
         */
        fun firstGem(msSinceFirstLaunch: Long, ref: CanvasRef, entry: CanvasEntry) = AnalyticsEvent(
            "first_gem",
            mapOf("ms_since_first_launch" to msSinceFirstLaunch, SOURCE to source(ref), ENTRY to entry.param),
        )

        /** The Tomorrow line on the Today card was tapped (T36): "Opens tomorrow", nothing opens. */
        val teaserTapped = AnalyticsEvent("teaser_tapped")

        /** The evening reminder's ask sheet showed (T35): [attempt] 1 after the first finish, 2 after the third. */
        fun reminderPromptShown(attempt: Int) = AnalyticsEvent("reminder_prompt_shown", mapOf("attempt" to attempt.toLong()))

        /** How the ask ended (T35): `granted` | `declined_in_app` | `denied_system`. */
        fun reminderPromptResult(result: String) = AnalyticsEvent("reminder_prompt_result", mapOf("result" to result))

        /** "Where did you find Gemmory?" (T56) was answered, or Skip was tapped: `video` | `community` | `friend` | `play_search` | `other` | `skip`. */
        fun whereFound(answer: WhereFoundAnswer) = AnalyticsEvent("where_found", mapOf("answer" to answer.value))

        /** Reminders turned on or off, or their time changed, in Settings or the ask (T35). [minutes]: since midnight. */
        fun reminderSettingsChanged(on: Boolean, minutes: Int) =
            AnalyticsEvent("reminder_settings_changed", mapOf("on" to on.toString(), "minutes" to minutes.toLong()))

        /** A reminder was posted (T35), logged from the background job under the saved consent (eng D6). */
        fun reminderShown(reason: ReminderReason) = AnalyticsEvent("reminder_shown", mapOf("reason" to reason.param))

        /** The evening's run came more than 2 h late or on a later date (T35), so nothing was posted. */
        fun reminderLate(minutes: Long) = AnalyticsEvent("reminder_late", mapOf("minutes" to minutes))

        /** A reminder was tapped (T35). */
        fun reminderOpened(reason: ReminderReason) = AnalyticsEvent("reminder_opened", mapOf("reason" to reason.param))

        /** The in-app review prompt asked Play for its sheet (T39): [attempt] 1-3. Play never says whether it showed. */
        fun reviewRequested(attempt: Int) = AnalyticsEvent("review_requested", mapOf("attempt" to attempt.toLong()))

        fun photoCanvasStarted(colors: ColorChoice) = AnalyticsEvent("photo_canvas_started", colors(colors))

        /** [progress]: shared before the last gem (#36), from the canvas or the gallery tile. */
        fun shareTapped(ref: CanvasRef, width: Int, height: Int, progress: Boolean) =
            AnalyticsEvent("share_tapped", canvas(ref, width, height) + (KIND to kind(progress)))

        /**
         * The player picked an app in the share sheet. [kind]: `progress` or `finished`. [cut]: `feed` when a feed app
         * got the feed cut (T51), else `full`.
         */
        fun shareCompleted(source: String, size: String, kind: String, cut: String = cut(feed = false)) =
            AnalyticsEvent("share_completed", mapOf(SOURCE to source, SIZE to size, KIND to kind, CUT to cut))

        fun cut(feed: Boolean): String = if (feed) "feed" else "full"

        /** The first picture finished on a new day (#33): the daily play streak is now [length] days. */
        fun streakDay(length: Int) = AnalyticsEvent("streak_day", mapOf("length" to length.toLong()))

        /**
         * The new streak day's celebration showed (#101): [length] days, [milestone] (7, 30, 50, 100 or 365; 0 for none)
         * and what kept it across a missed day ([savedBy]: `finish`, `day_off`, `vip_freeze`, `freeze`, or several
         * joined by `+`).
         */
        fun streakCelebrationShown(length: Int, milestone: Int, savedBy: String) = AnalyticsEvent(
            "streak_celebration_shown",
            mapOf("length" to length.toLong(), "milestone" to milestone.toLong(), "saved_by" to savedBy),
        )

        /**
         * The gift wheel landed on the streak freeze (#102, E7): [paid] is `freeze`, or `fills` when 2 were already held
         * (it pays 5 fills instead).
         */
        fun streakFreezeEarned(paid: String) = AnalyticsEvent("streak_freeze_earned", mapOf("paid" to paid))

        /** A new streak day spent [count] streak freezes on the missed days before it (#102, E5). */
        fun streakFreezeUsed(count: Int) = AnalyticsEvent("streak_freeze_used", mapOf("count" to count.toLong()))

        /** The streak screen showed a repair for a broken streak of [length] days (#102), once per opening. */
        fun streakRepairOffered(length: Int) = AnalyticsEvent("streak_repair_offered", mapOf("length" to length.toLong()))

        /** A broken streak was brought back (#102); [vip]: VIP's weekly free repair, else a video or the grace. */
        fun streakRepairCompleted(vip: Boolean) = AnalyticsEvent("streak_repair_completed", mapOf("vip" to if (vip) 1L else 0L))

        /** The gallery's keep-it-alive nudge showed (#102), once a day; [broken]: the repair variant. */
        fun streakNudgeShown(broken: Boolean) = AnalyticsEvent("streak_nudge_shown", mapOf("broken" to if (broken) 1L else 0L))

        /** The nudge was tapped (#102): [target] is `today`, `canvas`, `quick`, `repair` (the broken variant) or `none`. */
        fun streakNudgeTapped(target: String) = AnalyticsEvent("streak_nudge_tapped", mapOf("target" to target))

        /** The player picked an app in the share sheet for the [milestone] streak card (7, 30, 50, 100 or 365; #104). */
        fun streakShareCompleted(milestone: Int) = AnalyticsEvent("streak_share_completed", mapOf("milestone" to milestone.toLong()))

        /** The first home-screen streak widget was placed (#103). */
        fun streakWidgetAdded() = AnalyticsEvent("streak_widget_added", emptyMap())

        /**
         * The streak screen opened (#101), from [source]: `chip`, `celebration`, `celebration_repair`, `nudge` (#102) or
         * `widget` (#103).
         */
        fun streakScreenOpened(source: String) = AnalyticsEvent("streak_screen_opened", mapOf(SOURCE to source))

        /** The first gem on today's picture (#34). [vip]: it was VIP's "Today's pick", not a free grant. */
        fun todaysPictureStarted(ref: CanvasRef, width: Int, height: Int, vip: Boolean) =
            AnalyticsEvent("todays_picture_started", mapOf(SIZE to size(ref, width, height), "tier" to if (vip) "vip" else "free"))

        /**
         * A placement tool (#20) placed gems on this canvas for the first time since it opened. [tool]: `brush`,
         * `region` or `color`; [tier] is `vip` (the only tier with tools until #38 adds earned charges).
         */
        fun fillToolUsed(ref: CanvasRef, width: Int, height: Int, tool: String, tier: String) =
            AnalyticsEvent("fill_tool_used", mapOf("tool" to tool, SIZE to size(ref, width, height), "tier" to tier))

        /** An inventory item was earned (#38): [amount] of [item] from [source] (video, grace or the streak wheel). */
        fun inventoryEarned(item: Item, source: EarnSource, amount: Int) = AnalyticsEvent(
            "inventory_earned",
            mapOf("item" to item.param, "source" to source.param, "amount" to amount.toLong()),
        )

        /** One inventory item was spent (#38); [AMOUNT] is always 1 today, sent so a sum reads as items (D22). */
        fun inventorySpent(item: Item) = AnalyticsEvent("inventory_spent", mapOf("item" to item.param, AMOUNT to 1L))

        /**
         * The rewarded funnel (1.0.7 meanings, analytics audit D22). Every event carries [PLACEMENT] (the spot) and the
         * legacy `reward_type`. [rewardedOfferSeen]: an opt-in offer was fully shown and at least half visible, once per
         * offer moment. [rewardedOffered]: the offer was tapped (a rewarded sheet opened, or a spot's button). [rewardedWatched]:
         * the reward was earned. [rewardedUnavailable]: no video when it was tapped or opened.
         */
        fun rewardedOfferSeen(type: RewardType) = AnalyticsEvent("rewarded_offer_seen", reward(type))

        fun rewardedOffered(type: RewardType) = AnalyticsEvent("rewarded_offered", reward(type))

        fun rewardedWatched(type: RewardType) = AnalyticsEvent("rewarded_watched", reward(type))

        fun rewardedUnavailable(type: RewardType, reason: UnavailableReason) =
            AnalyticsEvent("rewarded_unavailable", reward(type) + ("reason" to reason.param))

        fun graceUnlockGranted(type: RewardType) = AnalyticsEvent("grace_unlock_granted", reward(type))

        /**
         * A pop-up ad moment's events (ad-moments eng E11) carry [MOMENT] (`fresh_completion` or `leave_canvas`) and
         * [RULES] (`new` or `classic`), so the 2-week read splits them.
         */
        private fun moment(moment: AdMoment, rules: AdRules): Map<String, Any> =
            mapOf(MOMENT to momentParam(moment), RULES to rules.name.lowercase())

        /** `moment`'s value: the moments a pop-up ad may follow (1.1.2 adds `halfway` and `canvas_open`), else `other`. */
        fun momentParam(moment: AdMoment): String = when (moment) {
            AdMoment.LEAVE_FRESH_COMPLETION -> "fresh_completion"
            AdMoment.LEAVE_CANVAS -> "leave_canvas"
            AdMoment.HALFWAY -> "halfway"
            AdMoment.OPEN_STARTED_CANVAS -> "canvas_open"
            else -> "other"
        }

        /** Today's interstitial showed (the fallback when no rewarded interstitial is loaded, 1.0.7). */
        fun interstitialShown(moment: AdMoment, rules: AdRules) =
            AnalyticsEvent("interstitial_shown", mapOf(PLACEMENT to "interstitial") + moment(moment, rules))

        /** The gallery banner loaded and showed (1.1.2), once per gallery visit: impressions are in AdMob. */
        fun bannerShown() = AnalyticsEvent("banner_shown", mapOf(PLACEMENT to "banner"))

        /** The rewarded interstitial's intro showed (1.0.7). Under the new rules a skip counts for that exit only (C3). */
        fun rewardedIntroShown(moment: AdMoment, rules: AdRules) =
            AnalyticsEvent("rewarded_offer_seen", mapOf(PLACEMENT to REWARDED_INTERSTITIAL) + moment(moment, rules))

        /** The rewarded interstitial's video was started from its intro (Watch now or the countdown). */
        fun rewardedIntroStarted(moment: AdMoment, rules: AdRules) =
            AnalyticsEvent("rewarded_offered", mapOf(PLACEMENT to REWARDED_INTERSTITIAL) + moment(moment, rules))

        /** The rewarded interstitial's reward was earned. */
        fun rewardedIntroWatched(moment: AdMoment, rules: AdRules) =
            AnalyticsEvent("rewarded_watched", mapOf(PLACEMENT to REWARDED_INTERSTITIAL) + moment(moment, rules))

        /**
         * A pop-up ad moment passed without an ad (ad-moments F4, eng E11). [rule] is the blocking `AdBlock` lowercased,
         * or a return-slot reason: `reminder_ask`, `review`, `collection_reward`; `no_fill` when allowed but nothing was
         * loaded.
         */
        fun interstitialBlocked(moment: AdMoment, rule: String, rules: AdRules) =
            AnalyticsEvent("interstitial_blocked", mapOf(RULE to rule) + moment(moment, rules))

        /**
         * Back from an unfinished canvas onto the gallery (ad-moments F3, eng E5). [progress] is the bucket: `0`,
         * `1_24`, `25_49`, `50_74`, `75_99`. Process death and swipe-away aren't seen: this is "left with Back".
         */
        fun canvasLeft(ref: CanvasRef, width: Int, height: Int, progress: String) =
            AnalyticsEvent("canvas_left", canvas(ref, width, height) + (PROGRESS to progress))

        /**
         * [period]: `weekly` or `yearly`. [source] (1.0.9): where the purchase was started, `paywall` or `ads_reminder`,
         * kept from its launch; `unknown` when it settled after the process that launched it was gone.
         */
        fun vipPurchased(period: String, source: String = PAYWALL) =
            AnalyticsEvent("vip_purchased", mapOf("period" to period, SOURCE to source))

        fun removeAdsPurchased(source: String = PAYWALL) = AnalyticsEvent("remove_ads_purchased", mapOf(SOURCE to source))

        /**
         * The paywall opened (1.0.6), the top of the purchase funnel. [source] is what opened it: `gallery` (the VIP
         * action), `membership` (Settings), the rewarded sheet's VIP line for `rewarded_picture`, `rewarded_photo`,
         * `rewarded_colors`, `rewarded_fills` or `streak_repair`, or `ads_reminder` (the 1.0.9 sheet's VIP row). A VIP
         * never sees it, so it is never logged for one.
         */
        fun paywallShown(source: String) = AnalyticsEvent("paywall_shown", mapOf(SOURCE to source))

        /**
         * Play's purchase sheet opened for [product] (1.0.6): `vip_weekly`, `vip_yearly` or `remove_ads`, our own
         * product ids, never the player's. Then `vip_purchased` / `remove_ads_purchased`, [purchaseCancelled] or
         * [purchaseFailed]. [source] (1.0.9): `paywall` or `ads_reminder`.
         */
        fun purchaseStarted(product: String, source: String = PAYWALL) =
            AnalyticsEvent("purchase_started", mapOf(PRODUCT to product, SOURCE to source))

        /** The player closed Play's purchase sheet for [product] without buying (1.0.6). */
        fun purchaseCancelled(product: String, source: String = PAYWALL) =
            AnalyticsEvent("purchase_cancelled", mapOf(PRODUCT to product, SOURCE to source))

        /** Play couldn't start or finish the purchase of [product] (1.0.9, eng D2): the "You weren't charged" line. */
        fun purchaseFailed(product: String, source: String = PAYWALL) =
            AnalyticsEvent("purchase_failed", mapOf(PRODUCT to product, SOURCE to source))

        /**
         * The "Don't want ads?" sheet showed after a pop-up ad (1.0.9): once a day at most. [rows] is `both`, or
         * `vip_only` when Play offers no Remove ads.
         */
        fun adsReminderSeen(rows: String) = AnalyticsEvent("ads_reminder_seen", mapOf("rows" to rows))

        /**
         * The sheet closed without a purchase that went through (1.0.9, eng D2): [how] is `not_now`, `dismiss` (swipe,
         * scrim or back), `after_failed` (closed after Play's error line), `after_pending` (closed while Play holds a
         * pending payment) or `left` (another screen took the gallery). Values: AdsReminderClose.
         */
        fun adsReminderClosed(how: String) = AnalyticsEvent("ads_reminder_closed", mapOf("how" to how))

        /**
         * The app asked Play to update it (1.0.10): [kind] `immediate` (below the catalog's minimum: Play's full-screen
         * update) or `flexible` (Play's dismissible sheet).
         */
        fun updatePrompted(kind: String) = AnalyticsEvent("update_prompted", mapOf("kind" to kind))

        /** The player backed out of Play's update ([kind] as [updatePrompted]); a forced one then closes the app. */
        fun updateDeclined(kind: String) = AnalyticsEvent("update_declined", mapOf("kind" to kind))

        /** Settings → Rate Gemmory was tapped (#210): the store page opens. Whether a rating followed, only Play knows. */
        val rateAppTapped = AnalyticsEvent("rate_app_tapped")

        /** Settings → Share Gemmory was tapped (#210): the share sheet opens with the `utm_source=invite` link. */
        val shareAppTapped = AnalyticsEvent("share_app_tapped")

        /** Settings → How to play opened (#211). */
        val howToPlayOpened = AnalyticsEvent("how_to_play_opened")

        /** How to play → Show tips again (#211): the first-time hints will show again. */
        val tipsReset = AnalyticsEvent("tips_reset")

        /**
         * A time-lapse was encoded (not a cached re-share): how long it took on this phone and how it ended (eng
         * finding 16). [outcome] as in EncodeManager.outcomeName.
         */
        fun timelapseMade(ref: CanvasRef, width: Int, height: Int, outcome: String, wallMs: Long) =
            AnalyticsEvent("timelapse_made", canvas(ref, width, height) + mapOf("outcome" to outcome, "wall_ms" to wallMs))

        const val SOURCE = "source"
        const val SIZE = "size"
        const val KIND = "kind"
        const val CUT = "cut"
        const val ENTRY = "entry"
        const val DAYS_SINCE_AVAILABLE = "days_since_available"
        const val COLLECTION_ID = "collection_id"
        const val EVENT_ID = "event_id"
        const val MYSTERY = "mystery"
        const val PRODUCT = "product"
        const val PLACEMENT = "placement"
        const val MOMENT = "moment"
        const val RULES = "rules"
        const val RULE = "rule"
        const val PROGRESS = "progress"
        const val AMOUNT = "amount"
        const val REWARDED_INTERSTITIAL = "rewarded_interstitial"

        /** Purchase sources (1.0.9): the paywall, or the "Don't want ads?" sheet. */
        const val PAYWALL = "paywall"
        const val ADS_REMINDER = "ads_reminder"
        const val UNKNOWN_SOURCE = "unknown"

        /** The `tier` user property (D22): what the player has, set after consent; never a user id. */
        const val TIER = "tier"

        /** The share's kind (#36): `progress` before the last gem, `finished` after it. */
        fun kind(progress: Boolean): String = if (progress) "progress" else "finished"

        fun source(ref: CanvasRef): String = when (ref.kind) {
            CanvasKind.PHOTO -> "photo"
            CanvasKind.BUNDLED -> "bundled"
            CanvasKind.REMOTE -> "remote"
        }

        /**
         * `starter` for the starter picture (never Quick, eng re-check), else the picker size whose grid this is
         * (`quick`, `medium`, `big`), else `other`.
         */
        fun size(ref: CanvasRef, width: Int, height: Int): String = when {
            ref.kind == CanvasKind.BUNDLED && ref.id == STARTER_ID -> "starter"
            else -> GridSpec.PICKER.firstOrNull { it.width == width && it.height == height }?.id?.substringBefore('-') ?: "other"
        }

        private const val STARTER_ID = "starter"

        private fun canvas(ref: CanvasRef, width: Int, height: Int) = mapOf(SOURCE to source(ref), SIZE to size(ref, width, height))

        private fun opened(entry: CanvasEntry, daysSinceAvailable: Long?): Map<String, Any> =
            mapOf<String, Any>(ENTRY to entry.param) + daysSinceAvailable?.let { mapOf(DAYS_SINCE_AVAILABLE to it) }.orEmpty()

        private fun collection(id: String?): Map<String, Any> = id?.let { mapOf(COLLECTION_ID to it) }.orEmpty()

        private fun event(id: String?): Map<String, Any> = id?.let { mapOf(EVENT_ID to it) }.orEmpty()

        private fun reward(type: RewardType) = mapOf("reward_type" to type.name.lowercase(), PLACEMENT to type.placement)

        private fun effort(effort: FinishEffort?): Map<String, Any> = effort?.let {
            buildMap {
                put("play_ms", it.playMillis)
                if (it.sittings > 0) put("sittings", it.sittings.toLong())
                it.daysOpen?.let { days -> put("days_open", days) }
            }
        }.orEmpty()

        /** `colors` = `fewer` | `standard` | `more` (#29): the choice, never the palette or the count. */
        private fun colors(choice: ColorChoice?): Map<String, Any> = choice?.let { mapOf("colors" to it.param) }.orEmpty()
    }
}

/**
 * Where a canvas was opened from (T36): the `entry` of `canvas_started`, `canvas_finished` and `day_played`. The
 * gallery's grid (and My Photos, and Preview's Start) is [GALLERY], the Today's picture card [TODAY_CARD]; the rest
 * come with the reminder (T35), collections (T37), the weekly event (T38), the streak nudge (#102) and a share link's
 * landing on a fresh install (T50).
 */
enum class CanvasEntry(val param: String) {
    GALLERY("gallery"),
    TODAY_CARD("today_card"),
    REMINDER("reminder"),
    COLLECTION("collection"),
    EVENT("event"),
    STREAK_NUDGE("streak_nudge"),
    SHARE_LINK("share_link"),
}

/** Why no rewarded video was there (design doc: no_fill | offline | timeout), plus `error` for anything else. */
enum class UnavailableReason(val param: String) {
    NO_FILL("no_fill"),
    OFFLINE("offline"),
    TIMEOUT("timeout"),
    ERROR("error"),
    ;

    companion object {
        fun of(failure: LoadFailure, online: Boolean): UnavailableReason = when {
            !online || failure == LoadFailure.NETWORK -> OFFLINE
            failure == LoadFailure.NO_FILL -> NO_FILL
            failure == LoadFailure.TIMEOUT -> TIMEOUT
            else -> ERROR
        }
    }
}

/**
 * How long a picture took (1.0.7, D22): [playMillis] active play time, [sittings] sessions that saved a gem (0 when
 * the picture was started before 1.0.7 counted them), [daysOpen] whole days since it was made (null when unknown).
 */
data class FinishEffort(val playMillis: Long, val sittings: Int, val daysOpen: Long?)

/** What the player has, for the `tier` user property (D22). */
enum class PlayerTier(val param: String) {
    FREE("free"),
    REMOVE_ADS("remove_ads"),
    VIP("vip"),
    ;

    companion object {
        fun of(entitlements: Entitlements): PlayerTier = when {
            entitlements.vip -> VIP
            entitlements.removeAds -> REMOVE_ADS
            else -> FREE
        }
    }
}

/** Firebase Analytics, or the platform log in debug builds and tests ([Logcat]; common since iOS Stage 1c, T64). */
interface Analytics {
    fun log(event: AnalyticsEvent)

    /** A user property (D22: only [AnalyticsEvent.TIER]); dropped like events before consent. */
    fun userProperty(name: String, value: String) = Unit

    /** Consent Mode v2 from the UMP result (R3-7). Collection runs only while analytics storage is granted. */
    fun consent(mode: ConsentModeV2) = Unit

    companion object {
        val Logcat = object : Analytics {
            override fun log(event: AnalyticsEvent) {
                logEvent("analytics ${event.name} ${event.params}")
            }

            override fun userProperty(name: String, value: String) {
                logEvent("analytics user_property $name=$value")
            }
        }

        val None = object : Analytics {
            override fun log(event: AnalyticsEvent) = Unit
        }

        fun forBuild(sendsToFirebase: Boolean, firebase: () -> Analytics): Analytics = if (sendsToFirebase) firebase() else Logcat

        /** Firebase's consent types for [mode], by their Consent Mode v2 names. */
        fun consentFlags(mode: ConsentModeV2): Map<String, Boolean> = mapOf(
            "analytics_storage" to mode.analyticsStorage,
            "ad_storage" to mode.adStorage,
            "ad_user_data" to mode.adUserData,
            "ad_personalization" to mode.adPersonalization,
        )
    }
}

/**
 * Analytics that drops every event until the first [consent] (T35, eng D6): a reminder, reboot or update can start the
 * app in the background and log at once, so nothing may reach Firebase before the saved consent does. The app
 * applies it first thing in onCreate; [applied] is what it last applied, for the connected test.
 */
class ConsentFirst(private val analytics: Analytics) : Analytics {
    @Volatile
    var applied: ConsentModeV2? = null
        private set

    override fun log(event: AnalyticsEvent) {
        if (applied != null) analytics.log(event)
    }

    override fun userProperty(name: String, value: String) {
        if (applied != null) analytics.userProperty(name, value)
    }

    override fun consent(mode: ConsentModeV2) {
        analytics.consent(mode)
        applied = mode
    }
}

/**
 * How a report names a canvas: a bundled picture by its id (`bundled/starter`), a photo canvas only by its kind,
 * since its id is the moment the player made it.
 */
val CanvasRef.reportLabel: String get() = when (kind) {
    CanvasKind.PHOTO -> "photo"
    CanvasKind.BUNDLED -> "bundled/$id"
    CanvasKind.REMOTE -> "remote/$id"
}

/** Writes an analytics [line] to the platform log ([Analytics.Logcat]). */
internal expect fun logEvent(line: String)
