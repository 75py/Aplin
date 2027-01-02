package com.nagopy.android.aplin.domain.usecase

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.nagopy.android.aplin.data.repository.DevicePolicyRepositoryImpl
import com.nagopy.android.aplin.data.repository.PackageRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Opens the page of every system app in Android's settings, and compares its button with the list of Aplin.
 * This takes several minutes, so it only runs when the rules change: see .github/workflows/disable-button.yml.
 */
@RunWith(AndroidJUnit4::class)
class DisableButtonTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun listMatchesTheButtonsOfTheSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PackageRepositoryImpl(context, context.packageManager)
        val categorize =
            CategorizePackageUseCase(repository, DevicePolicyRepositoryImpl(context.getSystemService(DevicePolicyManager::class.java)))
        val packages = runBlocking { LoadPackagesUseCase(repository, categorize).execute() }
        val listed = packages.disableablePackages.map { it.packageName }.toSet()
        val userApps = packages.userPackages.map { it.packageName }.toSet()
        val systemApps =
            packages.allPackages
                .map { it.packageName }
                .filterNot { it in userApps }
                .sorted()

        val start = SystemClock.elapsedRealtime()
        val buttons = systemApps.associateWith { name -> button(name).also { Log.i(TAG, "$name: $it, listed: ${name in listed}") } }
        val differences = systemApps.filter { (it in listed) != (buttons[it] == Button.CAN_BE_TAPPED) }.toSet()
        val correct = listed.count { buttons[it] == Button.CAN_BE_TAPPED }
        val summary =
            "Android ${Build.VERSION.SDK_INT}: ${systemApps.size - differences.size} of ${systemApps.size} system apps match, " +
                "$correct of the ${listed.size} listed apps have a button that can be tapped, " +
                "${(SystemClock.elapsedRealtime() - start) / 1000} s"
        Log.i(TAG, summary)

        assertTrue("Too few buttons were found. $summary", buttons.values.count { it == Button.CAN_BE_TAPPED } > MIN_BUTTONS)
        val known = KNOWN_DIFFERENCES.filter { Build.VERSION.SDK_INT in it.versions }.map { it.packageName }.toSet()
        (differences - known).forEach { logDetails(context, it) }
        val new = (differences - known).map { "$it: ${buttons[it]}, listed: ${it in listed}" }
        assertEquals("$summary. Not in KNOWN_DIFFERENCES", "", new.joinToString("\n"))
        assertEquals("$summary. No longer different, remove from KNOWN_DIFFERENCES", emptySet<String>(), known - differences)
    }

    private enum class Button { CAN_BE_TAPPED, GRAYED_OUT, MISSING }

    private fun button(packageName: String): Button {
        device.executeShellCommand(
            "am start -W -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$packageName -f 0x10008000",
        )
        device.wait(Until.hasObject(PAGE), PAGE_TIMEOUT)
        repeat(3) {
            // Not waitForIdle(): some pages never become idle, and it then takes 10 seconds for each app.
            Thread.sleep(SETTLE)
            try {
                // A page without the button gets a moment more, in case it is still being drawn.
                device.wait(Until.findObject(BUTTON), BUTTON_TIMEOUT)?.let {
                    return if (it.isEnabled && it.parent.isEnabled) Button.CAN_BE_TAPPED else Button.GRAYED_OUT
                }
                return Button.MISSING
            } catch (_: StaleObjectException) {
                // The page was redrawn. Look again.
            }
        }
        error("The page of $packageName does not stop changing")
    }

    /** What is needed to find out why the settings and Aplin disagree about an app. */
    private fun logDetails(
        context: Context,
        packageName: String,
    ) {
        val shown = button(packageName)
        val texts =
            device
                .findObjects(By.pkg(SETTINGS).text(Pattern.compile(".+", Pattern.DOTALL)))
                .mapNotNull {
                    try {
                        "${it.text} (${it.isEnabled}, ${it.parent?.isEnabled})"
                    } catch (_: StaleObjectException) {
                        null
                    }
                }
        val app = context.packageManager.getPackageInfo(packageName, 0).applicationInfo
        val setting = context.packageManager.getApplicationEnabledSetting(packageName)
        val sameSignature = context.packageManager.checkSignatures("android", packageName) == PackageManager.SIGNATURE_MATCH
        Log.i(
            TAG,
            "DETAILS $packageName: $shown, enabled: ${app?.enabled}, flags: ${app?.flags?.toString(16)}, path: ${app?.sourceDir}, " +
                "signed like Android: $sameSignature, setting: $setting, page: $texts",
        )
    }

    /** An app for which Aplin cannot know what the settings do. The test fails when it is not different any more. */
    private class KnownDifference(
        val packageName: String,
        val versions: IntRange,
        @Suppress("unused") val reason: String,
    )

    private companion object {
        const val TAG = "DisableButtonTest"
        const val PAGE_TIMEOUT = 5_000L
        const val SETTLE = 300L

        /** Android can draw the buttons more than a second after the rest of the page. Only a page without one takes this long. */
        const val BUTTON_TIMEOUT = 5_000L
        const val MIN_BUTTONS = 10
        const val SETTINGS = "com.android.settings"
        val BUTTON = By.pkg(SETTINGS).text(Pattern.compile("(?i)disable|enable"))

        /** Both the page with buttons and the one without them have at least one of these. */
        val PAGE = By.pkg(SETTINGS).text(Pattern.compile("(?i)force stop|storage.*|notifications|app notifications|permissions"))

        val KNOWN_DIFFERENCES =
            listOf(
                KnownDifference(
                    "com.android.nfc",
                    34..34,
                    "Already disabled on the emulator, and signed like Android. The public source grays the button out, " +
                        "but Google's settings let you tap \"Enable\".",
                ),
            )
    }
}
