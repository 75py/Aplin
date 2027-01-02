package com.nagopy.android.aplin.acceptance

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.regex.Pattern

/** What the tests of both variants need: a fresh app and device, and the hands and eyes of a person. */
class AplinDevice : TestWatcher() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()!!
    val device = UiDevice.getInstance(instrumentation)
    val packageManager = instrumentation.context.packageManager!!
    private val disabled = mutableSetOf<String>()
    private var shots = 0
    private var testName = ""
    private var splitTask: String? = null

    /** A fresh install, on the closed device. */
    override fun starting(description: Description) {
        testName = description.methodName
        fold()
        shell("logcat -c")
        shell("pm clear $APP")
        goHome()
        // One second after clearing, Android kills what is left of the app, even if it was opened again.
        Thread.sleep(2_000)
        letAppUseNetwork(false)
    }

    /** On a failure, keep what was on the screen and what the app logged. */
    override fun failed(
        e: Throwable,
        description: Description,
    ) {
        // Without a screenshot, the rest still says what went wrong.
        runCatching { screenshot("failed") }
        device.dumpWindowHierarchy(output("screen.xml"))
        output("log.txt").writeText(
            shell("logcat -d -s Ads UserMessagingPlatform ActivityTaskManager AndroidRuntime") +
                shell("top -b -n 1 -m 10") +
                shell("logcat -d -t 80 --pid=${shell("pidof $SETTINGS").trim().ifEmpty { "0" }}"),
        )
    }

    override fun finished(description: Description) {
        splitTask?.let { shell("$SPLIT_SCREEN exitSplitScreen $it") }
        disabled.forEach { shell("pm enable $it") }
        setSearchAppEnabled(false)
        keepMessages(null)
        setLanguage("en-US")
        setDarkTheme(false)
        device.setOrientationNatural()
        device.unfreezeRotation()
        fold()
        if (Build.VERSION.SDK_INT >= 33) shell("cmd locale set-app-locales $APP --user 0")
    }

    fun shell(command: String): String = device.executeShellCommand(command)

    /** The home key works a little later and could then close the app that a test has just opened. */
    fun goHome() {
        shell("cmd statusbar collapse")
        shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME")
    }

    fun openApp() {
        openAppAgain(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        find(HOME_TITLE)
        waitForLists()
    }

    /** Like a tap on the app's icon: the app continues where it was. */
    fun openAppAgain(flags: Int = 0) {
        val intent = packageManager.getLaunchIntentForPackage(APP)
        assertNotNull("$APP has no launcher icon", intent)
        instrumentation.context.startActivity(intent!!.addFlags(flags))
        find(By.pkg(APP))
    }

    private fun waitForLists() {
        find(By.pkg(APP).textStartsWith("$USER_APPS ("))
    }

    /** The number that the home screen shows for a list, such as 3 for "Disabled Apps (3)". */
    fun countOnHome(list: String): Int = scrollTo(By.pkg(APP).textStartsWith("$list (")).text.filter { it.isDigit() }.toInt()

    /** What Android does with an app in the background when it needs the memory. */
    fun closeInBackground() {
        goHome()
        Thread.sleep(2_000) // The app remembers its screen when it leaves the foreground.
        val end = System.currentTimeMillis() + TIMEOUT
        do {
            assertTrue("Android did not close the app", System.currentTimeMillis() < end)
            Thread.sleep(POLL)
            // On Android 8, "am kill" leaves the app alone. That emulator lets the tests be root instead.
            shell(if (Build.VERSION.SDK_INT < 28) "su 0 kill -9 ${shell("pidof $APP").trim()}" else "am kill $APP")
        } while (shell("pidof $APP").isNotBlank())
    }

    /** Puts the open app in the lower half of the screen, and another app in the upper half. */
    fun splitScreen() {
        instrumentation.context.startActivity(
            Intent(instrumentation.context, OtherAppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        find(OTHER_APP)
        openAppAgain()
        assertGone("The other app is still in front", OTHER_APP)
        val tasks = shell("dumpsys activity activities")
        val task = Regex("Task\\{\\S+ #(\\d+) type=standard A=\\d+:${Regex.escape(APP)} ").find(tasks)
        assertNotNull("Android has no task for $APP", task)
        splitTask = task!!.groupValues[1]
        shell("$SPLIT_SCREEN moveToSideStage $splitTask 1")
        val upper = find(OTHER_APP).visibleBounds
        val lower = find(HOME_TITLE).visibleBounds
        assertTrue("The screen is not split: $upper, $lower", upper.bottom <= lower.top)
        waitForLists()
    }

    fun openList(list: String) {
        scrollTo(By.pkg(APP).textStartsWith("$list ("))
        device.waitForIdle() // A tap while the list still moves only stops it.
        tap(By.pkg(APP).textStartsWith("$list ("))
        assertTrue("$list did not open", device.wait(Until.gone(By.pkg(APP).textStartsWith("$list (")), TIMEOUT))
    }

    fun openMenu(item: String) {
        tap(By.pkg(APP).desc("More options"))
        tap(By.pkg(APP).text(item))
    }

    /** Closes a dialog. The back key would still reach the dialog while it closes. */
    fun answer(button: String) {
        tap(By.pkg(APP).text(button))
        assertGone("The dialog did not close", By.pkg(APP).text(button))
    }

    /** Shares the open list, reads the names in the share sheet and closes it. */
    fun sharedPackages(screenshot: String? = null): List<String> {
        openMenu("Share")
        val text = find(SHARED_TEXT).text
        screenshot?.let { screenshot(it) }
        device.pressBack()
        assertTrue("The share sheet did not close", device.wait(Until.gone(By.pkg(SHARE_SHEET)), TIMEOUT))
        return text.lines().filter { it.isNotBlank() }
    }

    fun search(words: String) {
        if (!device.hasObject(SEARCH_FIELD)) tap(By.pkg(APP).desc("Search"))
        find(SEARCH_FIELD).text = words
        find(By.pkg(APP).text(words))
        device.waitForIdle()
    }

    /** All apps that the system settings show, too. Android hides the parts of itself that are modules. */
    fun installedApps(): List<PackageInfo> {
        val modules =
            if (Build.VERSION.SDK_INT >= 29) packageManager.getInstalledModules(0).mapNotNull { it.packageName }.toSet() else emptySet()
        return packages("").filterNot { it in modules }.map {
            packageManager.getPackageInfo(it, PackageManager.MATCH_DISABLED_COMPONENTS)
        }
    }

    /** The names that Android's own command lists, such as with "-3" the apps that did not come with the device. */
    fun packages(option: String): List<String> =
        shell("pm list packages --user 0 $option").lines().filter { it.isNotBlank() }.map { it.trim().removePrefix("package:") }

    fun label(app: PackageInfo): String = app.applicationInfo!!.loadLabel(packageManager).toString()

    fun isSystemApp(app: PackageInfo) = app.applicationInfo!!.flags and ApplicationInfo.FLAG_SYSTEM != 0

    /** Until the end of the test. */
    fun disable(name: String) {
        disabled += name
        shell("pm disable-user --user 0 $name")
        assertTrue("Android did not disable $name", name in packages("-d"))
    }

    fun enableAfterTest(name: String) {
        disabled += name
    }

    /**
     * Changes an app and waits until Android has told the other apps, which takes some seconds. Aplin listens to this while
     * it is on the screen. A person who returns to it later gets no such help, so Aplin has to look again by itself.
     */
    fun changeAndWaitUntilAppsAreTold(
        name: String,
        change: () -> Unit,
    ) {
        val told = AtomicBoolean()
        val last = AtomicLong()
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    last.set(SystemClock.uptimeMillis())
                    if (intent.data?.schemeSpecificPart == name) told.set(true)
                }
            }
        val changes = IntentFilter(Intent.ACTION_PACKAGE_CHANGED).apply { addDataScheme("package") }
        instrumentation.context.registerReceiver(receiver, changes)
        try {
            change()
            val end = SystemClock.uptimeMillis() + TOLD_TIMEOUT
            while (!told.get() || SystemClock.uptimeMillis() < last.get() + QUIET) {
                assertTrue("Android still tells the apps about changes", SystemClock.uptimeMillis() < end)
                Thread.sleep(POLL)
            }
        } finally {
            instrumentation.context.unregisterReceiver(receiver)
        }
    }

    /** Leaves only the search app of the tests, or none. */
    fun offerWebSearch(available: Boolean) {
        setSearchAppEnabled(available)
        // An app that the test before switched on again can appear a little later.
        var quiet = 0
        while (quiet < 6) {
            val others =
                packageManager
                    .queryIntentActivities(Intent(Intent.ACTION_WEB_SEARCH), 0)
                    .map { it.activityInfo.packageName }
                    .filter { it != instrumentation.context.packageName }
                    .toSet()
            others.forEach { disable(it) }
            quiet = if (others.isEmpty()) quiet + 1 else 0
            Thread.sleep(POLL)
        }
    }

    private fun setSearchAppEnabled(enabled: Boolean) =
        packageManager.setComponentEnabledSetting(
            ComponentName(instrumentation.context, ReceivedTextActivity::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )

    /** Short messages stay longer, like a person can choose in the accessibility settings. */
    fun keepMessages(millis: Long?) {
        shell("settings " + if (millis == null) "delete $MESSAGE_TIME" else "put $MESSAGE_TIME $millis")
    }

    /** Without a network, the Play version shows no ad. An ad looks different each time, so only one test has it. */
    fun letAppUseNetwork(allowed: Boolean) {
        if (Build.VERSION.SDK_INT < 34) return
        shell("cmd connectivity set-chain3-enabled true")
        shell("cmd connectivity set-package-networking-enabled $allowed $APP")
        // Google Play must not update an app while a test compares the lists.
        shell("cmd connectivity set-package-networking-enabled false com.android.vending")
    }

    fun setDarkTheme(dark: Boolean) {
        if (Build.VERSION.SDK_INT < 29) return
        shell("cmd uimode night ${if (dark) "yes" else "no"}")
        device.waitForIdle()
    }

    /** Closes the device with its hinge, so Android switches to the cover display. */
    fun fold() = moveHinge("fold") { it < INNER_WIDTH_DP }

    fun unfold() = moveHinge("unfold") { it >= INNER_WIDTH_DP }

    private fun moveHinge(
        command: String,
        expected: (Int) -> Boolean,
    ) {
        if (Build.VERSION.SDK_INT < 36) return // The emulator with the oldest Android is no foldable.
        val answer =
            Socket("10.0.2.2", CONSOLE_PORT).use { console ->
                console.soTimeout = TIMEOUT.toInt()
                val token = shell("cat /data/local/tmp/console-token").trim()
                console.outputStream.write("auth $token\n$command\nquit\n".toByteArray())
                console.inputStream.bufferedReader().readText()
            }
        assertFalse("The emulator did not $command: $answer", "KO" in answer)
        val end = System.currentTimeMillis() + TIMEOUT
        while (!expected(device.displaySizeDp.run { minOf(x, y) })) {
            assertTrue(
                "The display did not change after $command: ${device.displaySizeDp}, ${shell("cmd device_state state")}",
                System.currentTimeMillis() < end,
            )
            Thread.sleep(POLL)
        }
        // Closing can turn the screen off, and a little later.
        val keyguard = instrumentation.context.getSystemService(KeyguardManager::class.java)
        var on = 0
        while (on < 3) {
            assertTrue("The screen stays locked after $command", System.currentTimeMillis() < end + TIMEOUT)
            if (device.isScreenOn && !keyguard.isKeyguardLocked) {
                on++
            } else {
                on = 0
                device.wakeUp()
                shell("wm dismiss-keyguard")
            }
            Thread.sleep(POLL)
        }
        device.waitForIdle()
    }

    /** Changes the language of the whole device, like a person does in the settings. */
    fun setLanguage(tag: String) {
        if (instrumentation.context.resources.configuration.locales
                .toLanguageTags() == tag
        ) {
            return
        }
        val automation = instrumentation.uiAutomation
        shell("appops set ${instrumentation.context.packageName} WRITE_SETTINGS allow")
        automation.adoptShellPermissionIdentity("android.permission.CHANGE_CONFIGURATION", "android.permission.WRITE_SETTINGS")
        try {
            Class
                .forName("com.android.internal.app.LocalePicker")
                .getMethod("updateLocales", LocaleList::class.java)
                .invoke(null, LocaleList.forLanguageTags(tag))
        } finally {
            automation.dropShellPermissionIdentity()
        }
        device.waitForIdle()
    }

    fun scrollTo(selector: BySelector) = scroll(selector, Direction.DOWN)

    fun scrollUpTo(selector: BySelector) = scroll(selector, Direction.UP)

    private fun scroll(
        selector: BySelector,
        direction: Direction,
    ): UiObject2 {
        var tries = 0
        while (!device.wait(Until.hasObject(selector), SHORT) && tries++ < 6) {
            // Nothing scrolls when everything fits on the screen. The first one is the whole screen, not a row of apps.
            try {
                val list = device.findObject(By.pkg(APP).scrollable(true)) ?: continue
                when {
                    // A long list sometimes stops halfway.
                    tries <= 2 -> list.scrollUntil(direction, Until.hasObject(selector))
                    // In half a screen, one step can jump over a row. Look again in small steps, back and forth.
                    tries % 2 == 1 -> list.scrollInSmallSteps(direction, selector)
                    else -> list.scrollInSmallSteps(Direction.reverse(direction), selector)
                }
            } catch (_: StaleObjectException) {
                device.waitForIdle() // The screen before was still there, and is gone now.
            }
        }
        return find(selector)
    }

    private fun UiObject2.scrollInSmallSteps(
        direction: Direction,
        selector: BySelector,
    ) {
        // What scroll() returns can say "the end" too early, so look whether the list still moves.
        var unmoved = 0
        while (!device.hasObject(selector) && unmoved < 3) {
            val before = textsOfApp()
            scroll(direction, 0.3f)
            device.waitForIdle()
            unmoved = if (textsOfApp() == before) unmoved + 1 else 0
        }
    }

    private fun textsOfApp(): List<String> =
        device.findObjects(By.pkg(APP).text(Pattern.compile(".+", Pattern.DOTALL))).mapNotNull {
            try {
                it.text
            } catch (_: StaleObjectException) {
                null
            }
        }

    fun tap(selector: BySelector) = touch(selector) { it.click() }

    fun hold(selector: BySelector) = touch(selector) { it.click(LONG_PRESS) }

    /** Finds it again when the screen was redrawn between finding and touching. */
    private fun touch(
        selector: BySelector,
        action: (UiObject2) -> Unit,
    ) {
        repeat(3) {
            try {
                return action(find(selector))
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
        action(find(selector))
    }

    /**
     * Android's own app info page. In a rare run it stayed empty for more than 30 seconds, while Aplin was as fast as ever.
     * The page with the results says so when that happens again.
     */
    fun findOnAppInfo(text: String): UiObject2 {
        val start = System.currentTimeMillis()
        val found = find(By.pkg(SETTINGS).text(text), APP_INFO_TIMEOUT)
        val seconds = (System.currentTimeMillis() - start) / 1_000
        if (seconds > TIMEOUT / 1_000) output("retries.txt").appendText("Android's app info page showed \"$text\" after $seconds seconds\n")
        return found
    }

    fun find(
        selector: BySelector,
        timeout: Long = TIMEOUT,
    ): UiObject2 {
        val end = System.currentTimeMillis() + timeout
        var found: UiObject2?
        do {
            letTheHomeAppContinue() // Android can ask at any moment.
            found = device.wait(Until.findObject(selector), SHORT)
        } while (found == null && System.currentTimeMillis() < end)
        assertNotNull("Not on the screen: $selector", found)
        return found!!
    }

    fun waitForLandscape() {
        val end = System.currentTimeMillis() + TIMEOUT
        while (System.currentTimeMillis() < end) {
            try {
                if (find(By.pkg(APP).depth(0)).visibleBounds.run { width() > height() }) return
            } catch (_: StaleObjectException) {
                // The app is being drawn again for the new orientation.
            }
            Thread.sleep(POLL)
        }
        throw AssertionError("The app did not turn to landscape")
    }

    fun assertGone(
        message: String,
        selector: BySelector,
    ) = assertTrue(message, device.wait(Until.gone(selector), TIMEOUT))

    /**
     * On a busy machine, Android can ask whether to close the home app, and this covers every other screen.
     * Only for the home app: when the tested app does not respond, the test must fail.
     */
    private fun letTheHomeAppContinue() {
        if (!device.hasObject(By.text("Pixel Launcher isn't responding"))) return
        device.findObject(By.text("Wait"))?.click()
        device.waitForIdle()
    }

    fun screenshot(step: String): File {
        // The same status bar each time, so that the screenshots of two runs can be compared.
        for (demo in STATUS_BAR) shell("am broadcast -a com.android.systemui.demo -e command $demo")
        device.waitForIdle()
        Thread.sleep(SETTLE) // Rotation and switches are drawn a little later.
        val file = output("%02d-%s.png".format(++shots, step))
        assertTrue("No screenshot: $step", device.takeScreenshot(file, 0.5f, 90) && file.length() > 0)
        return file
    }

    /** How bright the empty left edge of the app is, from 0 to 1. */
    fun brightness(screenshot: File): Float {
        val picture = BitmapFactory.decodeFile(screenshot.path)
        return Color.luminance(picture.getPixel(2, picture.height / 2))
    }

    /** Gradle copies this directory to acceptance/build/outputs. */
    private fun output(name: String): File {
        val dir = File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")!!)
        dir.mkdirs()
        return File(dir, "$testName-$name")
    }

    fun assertSameApps(
        message: String,
        expected: Collection<String>,
        shown: Collection<String>,
    ) {
        val order = expected.zip(shown).firstOrNull { (a, b) -> a != b }
        val difference = "Missing: ${expected - shown.toSet()}, too many: ${shown - expected.toSet()}, first difference: $order"
        assertEquals("$message. $difference", expected.toList(), shown.toList())
    }

    companion object {
        const val USER_APPS = "Non-system Apps"
        const val DISABLEABLE_APPS = "Maybe Disableable Apps"
        const val DISABLED_APPS = "Disabled Apps"
        const val ALL_APPS = "All Apps"
        const val SHARE_SHEET = "com.android.intentresolver"
        const val SETTINGS = "com.android.settings"
        val HOME_TITLE: BySelector = By.pkg(APP).text("Aplin")
        val SHARED_TEXT: BySelector = By.pkg(SHARE_SHEET).text(Pattern.compile("[a-z][\\w.]*(\n[\\w.]+)*"))
        val SEARCH_FIELD: BySelector = By.pkg(APP).clazz("android.widget.EditText")
        val OTHER_APP: BySelector = By.pkg("com.nagopy.android.aplin.acceptance").text(OtherAppActivity.TEXT)
        const val SPLIT_SCREEN = "dumpsys activity service SystemUIService WMShell splitscreen"
        const val LONG_PRESS = 7_000L // Longer than acceptance.yml sets.
        const val MESSAGE_TIME = "secure accessibility_non_interactive_ui_timeout_ms"
        const val POLL = 500L
        const val INNER_WIDTH_DP = 600
        const val CONSOLE_PORT = 5554
        val STATUS_BAR =
            listOf(
                "enter",
                "clock -e hhmm 1200",
                "network -e wifi show -e level 4 -e fully true -e mobile hide",
                "battery -e level 100 -e plugged false",
                "notifications -e visible false",
            )
        const val SETTLE = 1_500L
        const val SHORT = 3_000L
        const val TIMEOUT = 20_000L
        const val APP_INFO_TIMEOUT = 60_000L
        const val TOLD_TIMEOUT = 90_000L
        const val QUIET = 5_000L
    }
}

/** The test also runs on the oldest Android that the app supports. The others run on the newest Android only. */
annotation class OldestAndroid
