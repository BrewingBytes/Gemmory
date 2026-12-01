package com.brewingbytes.gemmory.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.brewingbytes.gemmory.R
import com.brewingbytes.gemmory.copy.strings
import com.brewingbytes.gemmory.policy.Products
import com.brewingbytes.gemmory.ui.GemColors
import com.brewingbytes.gemmory.ui.GemSheet
import com.brewingbytes.gemmory.ui.GemTextButton
import com.brewingbytes.gemmory.ui.GemType
import com.brewingbytes.gemmory.ui.LocalFelt

const val ADS_REMINDER_REMOVE_TAG = "ads-reminder-remove"
const val ADS_REMINDER_VIP_TAG = "ads-reminder-vip"
const val ADS_REMINDER_DISMISS_TAG = "ads-reminder-dismiss"
const val ADS_REMINDER_MESSAGE_TAG = "ads-reminder-message"

/** How the sheet closed without a purchase (`ads_reminder_closed`'s `how`). */
object AdsReminderClose {
    const val NOT_NOW = "not_now"

    /** Swipe, the scrim or back: the sheet's dismiss can't tell them apart. */
    const val DISMISS = "dismiss"

    /** Closed while Play's error line showed. */
    const val AFTER_FAILED = "after_failed"

    /** Closed while Play holds a pending payment for Remove ads: not a "no". */
    const val AFTER_PENDING = "after_pending"

    /** Another screen took the gallery (a reminder or widget tap) while the sheet was up. */
    const val LEFT = "left"
}

/**
 * The "Don't want ads?" sheet (1.0.9, ads-reminder.md, design DR3-DR8): once a day on the gallery, right after a pop-up
 * ad that really played. [lead] is the reward the intro just paid, read first (DR3). Two equal option rows: Remove
 * pop-up ads (Play's one-time purchase, straight from here) first, See VIP (the paywall) second; no primary button,
 * then "Not now". While Play works the sheet stays open with the paywall's own lines (DR7); success closes it and the
 * gallery shows the usual "ads off" line. [removeAdsPrice] null (Play doesn't offer it) leaves the VIP row alone.
 */
@Composable
fun AdsReminderSheet(
    lead: String?,
    removeAdsPrice: Price?,
    purchase: PurchaseUi,
    onRemoveAds: () -> Unit,
    onVip: () -> Unit,
    onClose: (how: String) -> Unit,
    onSucceeded: () -> Unit,
    returnFocusTo: String? = null,
) {
    val copy = BillingCopy(strings())
    val succeeded by rememberUpdatedState(onSucceeded)
    LaunchedEffect(purchase is PurchaseUi.Succeeded) { if (purchase is PurchaseUi.Succeeded) succeeded() }
    val launching = purchase is PurchaseUi.Launching
    val pending = purchase == PurchaseUi.Pending(Products.REMOVE_ADS)
    val failed = purchase == PurchaseUi.Failed
    val dismissHow = when {
        failed -> AdsReminderClose.AFTER_FAILED
        pending -> AdsReminderClose.AFTER_PENDING
        else -> AdsReminderClose.DISMISS
    }
    GemSheet(stringResource(R.string.ads_reminder_title), onDismiss = { onClose(dismissHow) }, returnFocusTo = returnFocusTo, lead = lead) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (removeAdsPrice != null) {
                RemoveAdsRow(
                    removeAdsPrice,
                    enabled = !launching && !pending,
                    subtitle = stringResource(R.string.ads_reminder_ads_line),
                    opening = if ((purchase as? PurchaseUi.Launching)?.product == Products.REMOVE_ADS) stringResource(R.string.billing_opening) else null,
                    tag = ADS_REMINDER_REMOVE_TAG,
                    onClick = onRemoveAds,
                )
            }
            VipRow(enabled = !launching, onClick = onVip)
        }
        val message = when {
            pending -> copy.pending(Products.REMOVE_ADS)
            failed -> copy.purchaseFailed
            else -> null
        }
        if (message != null) {
            Text(
                message,
                style = GemType.body,
                color = GemColors.Bone,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .testTag(ADS_REMINDER_MESSAGE_TAG)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            GemTextButton(
                stringResource(if (pending) R.string.action_close else R.string.gift_not_now),
                {
                    onClose(
                        when {
                            failed -> AdsReminderClose.AFTER_FAILED
                            pending -> AdsReminderClose.AFTER_PENDING
                            else -> AdsReminderClose.NOT_NOW
                        },
                    )
                },
                Modifier.testTag(ADS_REMINDER_DISMISS_TAG),
            )
        }
    }
}

/**
 * "See VIP ›" with "Subscription: no ads at all, every picture, brush and fill tools" (DR6): the same option row as
 * Remove ads (DR4), the 8dp patina square as its VIP mark (never patina text on felt-raised, DR8).
 */
@Composable
private fun VipRow(enabled: Boolean, onClick: () -> Unit) {
    val raised = LocalFelt.current.raised
    val text = if (enabled) GemColors.Bone else GemColors.Bone.copy(alpha = 0.55f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) raised else raised.copy(alpha = 0.55f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(ADS_REMINDER_VIP_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(GemColors.Patina))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ads_reminder_vip), style = GemType.button, color = text)
            }
            Text(stringResource(R.string.ads_reminder_vip_line), style = GemType.label, color = text)
        }
        Text("›", style = GemType.button, color = text, modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics {})
    }
}
