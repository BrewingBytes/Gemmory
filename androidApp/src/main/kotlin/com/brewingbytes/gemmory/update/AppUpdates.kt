package com.brewingbytes.gemmory.update

import android.app.Activity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.brewingbytes.gemmory.policy.AppUpdatePolicy
import com.brewingbytes.gemmory.policy.UpdateAction
import com.brewingbytes.gemmory.review.ReviewPrefs
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.google.android.gms.tasks.Task
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What Play says about an update of this app (1.0.10). */
data class PlayUpdate(
    /** Play offers a newer build. */
    val available: Boolean,
    /** A forced update started earlier is still installing (the app was left during it): it must be resumed. */
    val inProgress: Boolean,
    /** A gentle update finished downloading and waits to be installed. */
    val downloaded: Boolean,
    val versionCode: Int?,
    val staleDays: Int?,
    val immediateAllowed: Boolean,
    val flexibleAllowed: Boolean,
)

/** Play's in-app update behind a port, so the decisions are tested without Play. */
interface UpdateGateway {
    /** Asks Play; null when Play can't tell (no Play Store, offline, a sideloaded build). Never throws. */
    suspend fun check(): PlayUpdate?

    /** Starts Play's [kind] flow for the update [check] found; false when Play wouldn't start it. */
    fun start(kind: UpdateAction): Boolean

    /** Installs a downloaded gentle update; Play restarts the app. */
    fun completeFlexible()
}

/**
 * The Play In-App Updates API. Play draws every screen of it (the full-screen update, the dismissible sheet and the
 * install), so the app adds no screen of its own; its result comes back through [launcher].
 */
class PlayUpdateGateway(
    activity: Activity,
    private val launcher: ActivityResultLauncher<IntentSenderRequest>,
) : UpdateGateway {
    private val manager: AppUpdateManager = AppUpdateManagerFactory.create(activity.applicationContext)
    private var last: AppUpdateInfo? = null

    override suspend fun check(): PlayUpdate? = try {
        val info = manager.appUpdateInfo.await().also { last = it }
        PlayUpdate(
            available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE,
            inProgress = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS,
            downloaded = info.installStatus() == InstallStatus.DOWNLOADED,
            versionCode = info.availableVersionCode().takeIf { it > 0 },
            staleDays = info.clientVersionStalenessDays(),
            immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
            flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override fun start(kind: UpdateAction): Boolean {
        val info = last ?: return false
        val type = if (kind == UpdateAction.IMMEDIATE) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
        return try {
            manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build())
        } catch (_: Exception) {
            false
        }
    }

    override fun completeFlexible() {
        manager.completeUpdate()
    }
}

/** A Play task's result, without the -ktx library (as Reviews does). */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val error = task.exception
        if (error != null) cont.resumeWithException(error) else cont.resume(task.result)
    }
}

/**
 * The update check (1.0.10), once a launch, at the gallery: never over a canvas, and only after the consent form has
 * settled. [required] reads the signed catalog's `minAndroidVersionCode` (the founder sets it with
 * `:shared:setMinAndroidVersion`); [installed] is this build's versionCode.
 */
class AppUpdates(
    private val gateway: UpdateGateway,
    private val prefs: ReviewPrefs,
    private val analytics: Analytics,
    private val installed: Int,
    private val required: suspend () -> Int?,
    private val today: () -> Long,
) {
    private var pending: UpdateAction? = null

    suspend fun onLaunch() {
        val u = gateway.check() ?: return
        when {
            u.downloaded -> gateway.completeFlexible()
            u.inProgress -> resumeForced()
            u.available -> {
                val action = AppUpdatePolicy.decide(
                    installed = installed,
                    available = u.versionCode,
                    required = required(),
                    staleDays = u.staleDays,
                    immediateAllowed = u.immediateAllowed,
                    flexibleAllowed = u.flexibleAllowed,
                    lastFlexibleDay = prefs.updateSheetDay,
                    today = today(),
                )
                if (action == UpdateAction.NONE) return
                if (action == UpdateAction.FLEXIBLE) prefs.updateSheetDay = today()
                if (gateway.start(action)) {
                    pending = action
                    analytics.log(AnalyticsEvent.updatePrompted(kind(action)))
                }
            }
        }
    }

    /** Back in the app: a forced update left half-way is resumed, as Play requires. */
    suspend fun onResume() {
        if (gateway.check()?.inProgress == true) resumeForced()
    }

    private fun resumeForced() {
        if (gateway.start(UpdateAction.IMMEDIATE)) pending = UpdateAction.IMMEDIATE
    }

    /**
     * Play's flow ended: [ok] it went ahead, [failed] Play itself failed. True when the app must close: the player
     * backed out of a forced update (it asks again at the next launch). A Play failure never locks anyone out.
     */
    fun onResult(ok: Boolean, failed: Boolean): Boolean {
        val kind = pending ?: return false
        pending = null
        if (ok || failed) return false
        analytics.log(AnalyticsEvent.updateDeclined(kind(kind)))
        return kind == UpdateAction.IMMEDIATE
    }

    private fun kind(action: UpdateAction) = if (action == UpdateAction.IMMEDIATE) IMMEDIATE else FLEXIBLE

    companion object {
        const val IMMEDIATE = "immediate"
        const val FLEXIBLE = "flexible"
    }
}
