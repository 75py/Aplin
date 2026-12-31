package com.nagopy.android.aplin.acceptance

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What only the version for F-Droid does. */
@RunWith(AndroidJUnit4::class)
class FossAcceptanceTest {
    @get:Rule
    val aplin = AplinDevice()

    @OldestAndroid
    @Test
    fun hasNoAdAndNoNetworkAccess(): Unit =
        with(aplin) {
            letAppUseNetwork(true)
            val permissions = packageManager.getPackageInfo(APP, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
            assertEquals(
                listOf("$APP.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", "android.permission.QUERY_ALL_PACKAGES"),
                permissions.sorted().sortedBy { it.startsWith("android") },
            )
            openApp()
            val ad = device.wait(Until.hasObject(By.pkg(APP).clazz("android.webkit.WebView")), AplinDevice.TIMEOUT)
            assertFalse("There is an ad", ad)
            screenshot("home")
        }
}
