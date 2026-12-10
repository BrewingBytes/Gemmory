package com.brewingbytes.gemmory.ads

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

const val GALLERY_BANNER_TAG = "gallery-banner"

/**
 * The gallery's adaptive banner (1.1.2, ad-placements.md): Free players only (the shell passes nothing for VIP, Remove
 * ads or when the catalog's `adsOff` lists `banner`), and only once ad requests are allowed. It takes no space until an
 * ad loaded, then sits under the gallery with an 8dp gap, never over a tile or the floating button. It loads on the
 * gallery and is destroyed with it, so nothing of it runs during play.
 */
@Composable
fun GalleryBanner(gateway: AdGateway, onShown: () -> Unit) {
    if (!gateway.canRequestAds() || AdUnits.GALLERY_BANNER.isEmpty()) return
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth.value.toInt()
        val size = remember(width) { AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, width) }
        var loaded by remember { mutableStateOf(false) }
        val view = remember(size) {
            AdView(context).apply {
                adUnitId = AdUnits.GALLERY_BANNER
                setAdSize(size)
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        if (!loaded) onShown()
                        loaded = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        loaded = false
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        }
        DisposableEffect(view) { onDispose { view.destroy() } }
        AndroidView(
            factory = { view },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (loaded) 8.dp else 0.dp)
                .height(if (loaded) size.height.dp else 0.dp)
                .testTag(GALLERY_BANNER_TAG),
        )
    }
}
