package com.nagopy.android.aplin.ui.ads.compose

import android.content.res.Resources
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.nagopy.android.aplin.BuildConfig
import com.nagopy.android.aplin.ui.ads.AdsStatus
import logcat.logcat

@Composable
fun AdBanner(adsStatus: AdsStatus) {
    if (adsStatus != AdsStatus.Ready) {
        return
    }
    val context = LocalContext.current
    val size =
        remember {
            val displayMetrics = Resources.getSystem().displayMetrics
            val width = (displayMetrics.widthPixels / displayMetrics.density).toInt()
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width)
        }

    AndroidView(
        // Keeps the place of the ad free while it loads. Otherwise the list would move under the finger.
        modifier = Modifier.fillMaxWidth().heightIn(min = size.height.dp),
        factory = {
            AdView(it).apply {
                loadAd(BannerAdRequest.Builder(BuildConfig.AD_UNIT_ID, size).build(), LogFailure)
            }
        },
        onRelease = { it.destroy() },
    )
}

/** [AdView] shows the ad by itself, so only a failure is worth a note. */
private object LogFailure : AdLoadCallback<BannerAd> {
    override fun onAdFailedToLoad(adError: LoadAdError) {
        logcat { "Ad failed to load: ${adError.code}" }
    }
}
