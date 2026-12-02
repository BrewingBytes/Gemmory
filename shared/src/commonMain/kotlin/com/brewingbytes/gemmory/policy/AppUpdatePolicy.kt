package com.brewingbytes.gemmory.policy

/** What the gallery asks Play for at launch (1.0.10). */
enum class UpdateAction {
    NONE,

    /** Play's full-screen update: the app can't be used until it's done. Only for a build below the catalog's minimum. */
    IMMEDIATE,

    /** Play's dismissible sheet; the download runs in the background and installs at the next launch. */
    FLEXIBLE,
}

/**
 * When Gemmory asks Play to update it (1.0.10). Pure, so it's unit-tested without Play.
 *
 * - Forced (IMMEDIATE): this build is below the signed catalog's `minAndroidVersionCode` and Play offers a build at or
 *   above it (forcing toward a build that is still below the minimum would only loop). Play must allow the flow; when
 *   it only allows the flexible one, that is offered instead, every launch.
 * - Gentle (FLEXIBLE): Play has offered a newer build for at least [FLEXIBLE_STALE_DAYS] days (auto-update usually gets
 *   there first) and the sheet hasn't shown in the last [FLEXIBLE_EVERY_DAYS] days.
 */
object AppUpdatePolicy {
    const val FLEXIBLE_STALE_DAYS = 3
    const val FLEXIBLE_EVERY_DAYS = 7

    /**
     * [installed] this build's versionCode; [available] Play's newer versionCode, null when Play offers none;
     * [required] the catalog's minimum, null when none; [staleDays] how long Play has offered it (null: unknown);
     * [lastFlexibleDay] the local epoch day the gentle sheet last showed; [today] the local epoch day.
     */
    fun decide(
        installed: Int,
        available: Int?,
        required: Int?,
        staleDays: Int?,
        immediateAllowed: Boolean,
        flexibleAllowed: Boolean,
        lastFlexibleDay: Long?,
        today: Long,
    ): UpdateAction {
        if (available == null || available <= installed) return UpdateAction.NONE
        val forced = required != null && installed < required && available >= required
        if (forced && immediateAllowed) return UpdateAction.IMMEDIATE
        if (forced && flexibleAllowed) return UpdateAction.FLEXIBLE
        val stale = (staleDays ?: 0) >= FLEXIBLE_STALE_DAYS
        val rested = lastFlexibleDay == null || today - lastFlexibleDay >= FLEXIBLE_EVERY_DAYS
        return if (stale && rested && flexibleAllowed) UpdateAction.FLEXIBLE else UpdateAction.NONE
    }
}
