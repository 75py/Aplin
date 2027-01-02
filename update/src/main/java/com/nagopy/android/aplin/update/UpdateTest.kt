package com.nagopy.android.aplin.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The test uses the version that is on Google Play now and then installs the new one over it, like Google Play does.
 * What a person has chosen must still be there.
 */
@RunWith(AndroidJUnit4::class)
class UpdateTest : UpdateDevice() {
    @Before
    fun installThePublishedVersion() {
        installPublished()
        // Without a network, the app shows no ad. An ad looks different each time.
        shell("cmd connectivity set-chain3-enabled true")
        shell("cmd connectivity set-package-networking-enabled false $APP")
    }

    @Test
    fun displayItemsAndSortOrderStay() {
        openApp()
        openUserApps()
        assertFalse("Shown before it was chosen", device.hasObject(VERSION_LINE))
        openPreferences()
        tap(By.pkg(APP).text("Display items"))
        listOf("First install time", "Version name").forEach { tap(By.pkg(APP).text(it)) }
        answer("OK")
        find(By.pkg(APP).text(CHOSEN_ITEMS))
        tap(By.pkg(APP).text("Sort order"))
        tap(By.pkg(APP).text(CHOSEN_ORDER))
        answer("OK")
        find(By.pkg(APP).text(CHOSEN_ORDER))
        screenshot("before")

        goHome()
        update()
        openApp()
        openUserApps()
        find(VERSION_LINE)
        find(By.pkg(APP).textStartsWith("First install: "))
        assertFalse("An item that was not chosen", device.hasObject(By.pkg(APP).textStartsWith("Last update: ")))
        screenshot("list-after")
        openPreferences()
        find(By.pkg(APP).text(CHOSEN_ITEMS))
        find(By.pkg(APP).text(CHOSEN_ORDER))
        screenshot("after")

        // And they can still be changed.
        tap(By.pkg(APP).text("Display items"))
        tap(By.pkg(APP).text("Version name"))
        answer("OK")
        find(By.pkg(APP).text("First install time"))
    }

    private fun openUserApps() {
        val title = By.pkg(APP).textStartsWith("Non-system Apps (")
        find(title)
        device.waitForIdle()
        tap(title)
        assertTrue("The list did not open", device.wait(Until.gone(title), TIMEOUT))
    }

    private fun openPreferences() {
        tap(By.pkg(APP).desc("More options"))
        tap(By.pkg(APP).text("Preferences"))
    }

    /** Closes a dialog. The next tap would still reach the dialog while it closes. */
    private fun answer(button: String) {
        tap(By.pkg(APP).text(button))
        assertTrue("The dialog did not close", device.wait(Until.gone(By.pkg(APP).text(button)), TIMEOUT))
    }

    private companion object {
        val VERSION_LINE = By.pkg(APP).textStartsWith("Version: ")
        const val CHOSEN_ITEMS = "First install time, Version name"
        const val CHOSEN_ORDER = "Package name"
    }
}
