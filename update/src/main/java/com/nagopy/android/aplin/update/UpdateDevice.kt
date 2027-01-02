package com.nagopy.android.aplin.update

import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestName
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import java.net.Socket

/** Installs the two versions, operates the device and takes the screenshots. */
abstract class UpdateDevice {
    @get:Rule
    val testName = TestName()

    protected val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val device: UiDevice = UiDevice.getInstance(instrumentation)
    private var shots = 0

    /** On a failure, keep what was on the screen and what the app logged. */
    @get:Rule
    val evidence =
        object : TestWatcher() {
            override fun failed(
                e: Throwable,
                description: Description,
            ) {
                // Without a screenshot, the rest still says what went wrong.
                runCatching { screenshot("failed") }
                device.dumpWindowHierarchy(output("screen.xml"))
                output("log.txt").writeText(
                    shell("logcat -d -s ActivityManager ActivityTaskManager AndroidRuntime PackageManager")
                        .lineSequence()
                        .filterNot { "frozen apps" in it || "freezer binder" in it }
                        .joinToString("\n"),
                )
            }
        }

    @Before
    fun prepareTheDevice() {
        fold()
        shell("logcat -c")
        goHome()
    }

    protected fun installPublished() {
        // Gradle has installed the new version.
        shell("pm uninstall $APP")
        assertNull("The app is still there", installed())
        assertEquals("Success", shell("pm install /data/local/tmp/published.apk").trim())
    }

    /** Installs the new version over the published one. Nothing opens the app. */
    protected fun update() {
        val before = installed()!!
        assertEquals("Success", shell("pm install -r /data/local/tmp/new.apk").trim())
        val after = installed()!!
        assertEquals("This was no update", before.firstInstallTime, after.firstInstallTime)
        assertTrue("This was no update", after.lastUpdateTime > before.lastUpdateTime)
    }

    private fun installed(): PackageInfo? = runCatching { instrumentation.context.packageManager.getPackageInfo(APP, 0) }.getOrNull()

    protected fun shell(command: String): String = device.executeShellCommand(command)

    /** The home key works a little later and could then close the app that a test has just opened. */
    protected fun goHome() {
        shell("cmd statusbar collapse")
        shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME")
        Thread.sleep(SETTLE)
    }

    protected fun openApp() {
        val intent = instrumentation.context.packageManager.getLaunchIntentForPackage(APP)
        assertNotNull("$APP has no launcher icon", intent)
        instrumentation.context.startActivity(intent!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))
        find(By.pkg(APP).text(APP_NAME))
        device.waitForIdle()
    }

    /**
     * On a busy machine, Android can ask whether to close the home app, and this covers every other screen.
     * Only for the home app: when the tested app does not respond, the test must fail.
     */
    private fun letTheHomeAppContinue() {
        if (!device.hasObject(By.text("Pixel Launcher isn't responding"))) return
        device.findObject(By.text("Wait"))?.click()
        device.waitForIdle()
    }

    protected fun find(selector: BySelector): UiObject2 {
        val end = System.currentTimeMillis() + TIMEOUT
        var found: UiObject2?
        do {
            letTheHomeAppContinue() // Android can ask at any moment.
            found = device.wait(Until.findObject(selector), SHORT)
        } while (found == null && System.currentTimeMillis() < end)
        assertNotNull("Not on the screen: $selector", found)
        return found!!
    }

    /** Finds it again when the screen was redrawn between finding and tapping. */
    protected fun tap(selector: BySelector) {
        repeat(3) {
            try {
                return find(selector).click()
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
        find(selector).click()
    }

    /** Closes the device with its hinge, so that it is a phone of the usual size. */
    private fun fold() {
        val answer =
            Socket("10.0.2.2", CONSOLE_PORT).use { console ->
                console.soTimeout = TIMEOUT.toInt()
                val token = shell("cat /data/local/tmp/console-token").trim()
                console.outputStream.write("auth $token\nfold\nquit\n".toByteArray())
                console.inputStream.bufferedReader().readText()
            }
        assertFalse("The emulator did not fold: $answer", "KO" in answer)
        val end = System.currentTimeMillis() + TIMEOUT
        while (device.displaySizeDp.run { minOf(x, y) } >= INNER_WIDTH_DP) {
            assertTrue("The display did not change: ${device.displaySizeDp}", System.currentTimeMillis() < end)
            Thread.sleep(POLL)
        }
        // Closing can turn the screen off.
        device.wakeUp()
        shell("wm dismiss-keyguard")
        device.waitForIdle()
    }

    protected fun screenshot(step: String) {
        for (demo in STATUS_BAR) shell("am broadcast -a com.android.systemui.demo -e command $demo")
        device.waitForIdle()
        Thread.sleep(SETTLE) // Switches are drawn a little later.
        val file = output("%02d-%s.png".format(++shots, step))
        assertTrue("No screenshot: $step", device.takeScreenshot(file, 0.5f, 90) && file.length() > 0)
    }

    /** Gradle copies this directory to update/build/outputs. */
    private fun output(name: String): File {
        val dir = File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")!!)
        dir.mkdirs()
        return File(dir, "${testName.methodName}-$name")
    }

    companion object {
        const val APP = "com.nagopy.android.aplin"
        private const val APP_NAME = "Aplin"
        const val SETTLE = 2_000L
        const val SHORT = 3_000L
        const val TIMEOUT = 20_000L
        const val POLL = 500L
        private const val INNER_WIDTH_DP = 600
        private const val CONSOLE_PORT = 5554
        private val STATUS_BAR =
            listOf(
                "enter",
                "clock -e hhmm 1200",
                "network -e wifi show -e level 4 -e fully true -e mobile hide",
                "battery -e level 100 -e plugged false",
                "notifications -e visible false",
            )
    }
}
