package com.nagopy.android.aplin.acceptance

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.ALL_APPS
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What only the version for Google Play does. The build has the test ads of Google. */
@RunWith(AndroidJUnit4::class)
class PlayAcceptanceTest {
    @get:Rule
    val aplin = AplinDevice()

    @Test
    fun adIsShownBelowTheLists(): Unit =
        with(aplin) {
            letAppUseNetwork(true)
            // Google Play services load the ad. After other tests switched apps off and on, they once could not.
            shell("am force-stop com.google.android.gms")
            openApp()
            // The ad server does not always have an answer, so open the app once more.
            if (!device.wait(Until.hasObject(AD), AplinDevice.TIMEOUT)) openApp()
            val ad = find(AD).visibleBounds
            assertTrue("The ad is not at the bottom: $ad", ad.top > device.displayHeight * 3 / 4)
            screenshot("home")
            openList(ALL_APPS)
            find(AD)
            screenshot("list")
            // Turning the device draws a new ad, and a new start of the app in the same process asks for ads again.
            device.setOrientationLandscape()
            waitForLandscape()
            find(AD)
            screenshot("landscape")
            device.setOrientationNatural()
            openApp()
            find(AD)
            screenshot("opened-again")
        }

    private companion object {
        val AD = By.pkg(APP).clazz("android.webkit.WebView")
    }
}
