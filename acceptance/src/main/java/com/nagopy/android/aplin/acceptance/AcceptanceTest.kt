package com.nagopy.android.aplin.acceptance

import android.content.pm.PackageInfo
import android.view.accessibility.AccessibilityEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.ALL_APPS
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.DISABLEABLE_APPS
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.DISABLED_APPS
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.HOME_TITLE
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.OTHER_APP
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.SEARCH_FIELD
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.SETTINGS
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.TIMEOUT
import com.nagopy.android.aplin.acceptance.AplinDevice.Companion.USER_APPS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One test per thing a person can do with the app. Every step leaves a screenshot. */
@RunWith(AndroidJUnit4::class)
class AcceptanceTest {
    @get:Rule
    val aplin = AplinDevice()

    @OldestAndroid
    @Test
    fun homeCountsTheAppsOfEachKind(): Unit =
        with(aplin) {
            disable(MAPS)
            openApp()
            assertEquals(USER_APPS, packages("-3").size, countOnHome(USER_APPS))
            screenshot("top")
            assertEquals(DISABLED_APPS, packages("-d").size, countOnHome(DISABLED_APPS))
            assertEquals(ALL_APPS, installedApps().size, countOnHome(ALL_APPS))
            scrollTo(By.pkg(APP).text("Open source licenses"))
            screenshot("bottom")
        }

    @Test
    fun eachListHoldsItsAppsAndCanBeShared(): Unit =
        with(aplin) {
            disable(MAPS)
            openApp()
            val expected =
                mapOf(
                    USER_APPS to packages("-3"),
                    DISABLED_APPS to packages("-d"),
                    ALL_APPS to installedApps().map { it.packageName },
                )
            for ((list, apps) in expected) {
                openList(list)
                val name = list.substringBefore(' ')
                screenshot(name)
                assertSameApps(list, apps.sorted(), sharedPackages(if (list == USER_APPS) "share-sheet" else null).sorted())
                tap(By.pkg(APP).desc("Back"))
                find(HOME_TITLE)
            }
        }

    /** Android's own app info page knows which app can be disabled. */
    @Test
    fun disableableAppsAreThoseThatAndroidLetsDisable(): Unit =
        with(aplin) {
            openApp()
            openList(DISABLEABLE_APPS)
            screenshot("list")
            val listed = sharedPackages()
            val apps =
                listOf(
                    YOUTUBE,
                    MAPS,
                    "com.android.chrome",
                    "com.android.vending",
                    "com.google.android.gms", // Inside a module since Android 17, but with a button.
                    SETTINGS,
                    "com.android.systemui",
                    LAUNCHER,
                )
            val android = apps.filter { canBeDisabled(it) }
            assertTrue("Android lets disable only $android", YOUTUBE in android && SETTINGS !in android)
            assertEquals(android, apps.filter { it in listed })
            assertTrue("Did not come with the device: $listed", listed.none { it in packages("-3") })

            // Most apps inside modules have no button at all in the settings. Since Android 17, a module can ask for it.
            val inModules = installedApps().filter { it.applicationInfo!!.sourceDir.startsWith("/apex/") }.map { it.packageName }
            assertTrue("No app is inside a module", inModules.isNotEmpty())
            val (listedInModules, others) = inModules.partition { it in listed }
            assertTrue("Every app inside a module is listed", others.isNotEmpty())
            // Some of them are already disabled. Only for these, Android offers to enable them.
            val disabled = packages("-d")
            assertEquals(
                "Inside a module",
                emptyList<String>(),
                listedInModules.filterNot { hasButton(it, if (it in disabled) "Enable" else "Disable") },
            )
        }

    private fun AplinDevice.canBeDisabled(name: String): Boolean = hasButton(name, "Disable")

    /** Whether Android's page about the app has the button, and it can be tapped. */
    private fun AplinDevice.hasButton(
        name: String,
        text: String,
    ): Boolean {
        shell("am start -W -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$name -f 0x10008000")
        findOnAppInfo("Force stop")
        return device.findObject(By.pkg(SETTINGS).text(text))?.let { it.isEnabled && it.parent.isEnabled } ?: false
    }

    @OldestAndroid
    @Test
    fun appCanBeDisabledFromTheList(): Unit =
        with(aplin) {
            enableAfterTest(YOUTUBE)
            openApp()
            openList(DISABLEABLE_APPS)
            scrollTo(By.pkg(APP).text(YOUTUBE))
            screenshot("listed")
            tap(By.pkg(APP).text(YOUTUBE))
            findOnAppInfo("YouTube")
            screenshot("app-info")
            changeAndWaitUntilAppsAreTold(YOUTUBE) {
                tap(By.pkg(SETTINGS).text(ignoringCase("Disable")))
                tap(By.pkg(SETTINGS).text(ignoringCase("Disable app")))
                find(By.pkg(SETTINGS).text(ignoringCase("Enable")))
            }
            device.pressBack()
            find(By.pkg(APP).text(DISABLEABLE_APPS))
            device.pressBack()
            find(HOME_TITLE)
            assertAllDisabledAppsAreCounted(YOUTUBE)
            openList(DISABLED_APPS)
            find(By.pkg(APP).text(YOUTUBE))
            screenshot("disabled")
        }

    /** Turning the device while the settings are open makes Android start Aplin's screen anew. */
    @Test
    fun listIsUpToDateWhenTheDeviceWasTurnedInTheSettings(): Unit =
        with(aplin) {
            openApp()
            openList(DISABLEABLE_APPS)
            scrollTo(By.pkg(APP).text(YOUTUBE))
            tap(By.pkg(APP).text(YOUTUBE))
            findOnAppInfo("YouTube")
            device.setOrientationLandscape()
            changeAndWaitUntilAppsAreTold(YOUTUBE) { disable(YOUTUBE) }
            device.pressBack()
            find(By.pkg(APP).text(DISABLEABLE_APPS))
            device.setOrientationNatural()
            device.pressBack()
            find(HOME_TITLE)
            assertAllDisabledAppsAreCounted(YOUTUBE)
            screenshot("home")
        }

    /** The list stays open, so a person can go through several apps. */
    @Test
    fun appInfoOpensInTheOtherHalfOfASplitScreen(): Unit =
        with(aplin) {
            openApp()
            splitScreen()
            screenshot("split")
            for ((name, title) in listOf(APP to "Aplin", instrumentation.context.packageName to "Acceptance tests")) {
                tap(By.pkg(APP).text(name))
                val settings = findOnAppInfo(title).visibleBounds
                val list = find(HOME_TITLE).visibleBounds
                assertTrue("Not in the other half: $settings, $list", settings.bottom <= list.top)
                assertFalse("The other app is still there", device.hasObject(OTHER_APP))
                screenshot("app-info-of-${title.replace(' ', '-')}")
            }
        }

    /** Aplin stays on the screen all the time, so nothing but the change itself tells it to look again. */
    @Test
    fun listIsUpToDateBesideTheSettingsInASplitScreen(): Unit =
        with(aplin) {
            enableAfterTest(YOUTUBE)
            openApp()
            splitScreen()
            openList(DISABLEABLE_APPS)
            scrollTo(By.pkg(APP).text(YOUTUBE))
            tap(By.pkg(APP).text(YOUTUBE))
            findOnAppInfo("YouTube")
            tap(By.pkg(APP).desc("Back"))
            find(HOME_TITLE)
            scrollTo(By.pkg(APP).textStartsWith("$DISABLED_APPS ("))
            screenshot("before")
            tap(By.pkg(SETTINGS).text("Disable"))
            tap(By.pkg(SETTINGS).text("Disable app"))
            find(By.pkg(SETTINGS).text("Enable"))
            assertAllDisabledAppsAreCounted(YOUTUBE)
            screenshot("after")
            openList(DISABLED_APPS)
            scrollTo(By.pkg(APP).text(YOUTUBE))
            find(By.pkg(SETTINGS).text("Enable"))
            screenshot("list")
        }

    /** Android can switch off a few more apps itself in the first minutes, so the count before does not help. */
    private fun AplinDevice.assertAllDisabledAppsAreCounted(including: String) {
        val expected = packages("-d")
        assertTrue("Android did not disable $including", including in expected)
        scrollTo(By.pkg(APP).textStartsWith("$DISABLED_APPS ("))
        if (device.wait(Until.hasObject(By.pkg(APP).text("$DISABLED_APPS (${expected.size})")), TIMEOUT)) return
        fail("$DISABLED_APPS shows ${countOnHome(DISABLED_APPS)} apps, not ${expected.size}")
    }

    @OldestAndroid
    @Test
    fun searchNarrowsEveryList(): Unit =
        with(aplin) {
            openApp()
            val all = countOnHome(ALL_APPS)
            // Upper and lower case do not matter, as in most searches. These words are in the name only, not in com.google.android.gms.
            search("play services")
            screenshot("by-name")
            assertEquals(USER_APPS, 0, countOnHome(USER_APPS))
            openList(ALL_APPS)
            find(By.pkg(APP).text("Google Play services"))
            screenshot("list")

            search("com.google.android.Apps.Maps")
            find(By.pkg(APP).text("Maps"))
            assertGone("Google Play services are still listed", By.pkg(APP).text("Google Play services"))
            screenshot("by-package")
            search("no such app")
            assertGone("Maps is still listed", By.pkg(APP).text("Maps"))
            screenshot("nothing-found")

            tap(CLEAR) // The first tap removes the words, the second closes the field.
            assertGone("The words are still there", By.pkg(APP).text("no such app"))
            tap(CLEAR)
            assertGone("The search field is still open", SEARCH_FIELD)
            screenshot("closed")
            device.pressBack()
            find(HOME_TITLE)
            assertEquals("All apps are back", all, countOnHome(ALL_APPS))
        }

    @OldestAndroid
    @Test
    fun displayItemsAreShownInTheLists(): Unit =
        with(aplin) {
            openApp()
            val app = packageManager.getPackageInfo(APP, 0)
            val lines =
                listOf(
                    "First install: ${time(app.firstInstallTime)}",
                    "Last update: ${time(app.lastUpdateTime)}",
                    "Version: ${app.versionName}",
                )
            openList(USER_APPS)
            lines.forEach { assertFalse("Shown before it was chosen: $it", device.hasObject(By.pkg(APP).text(it))) }

            openMenu("Preferences")
            find(By.pkg(APP).text("None selected"))
            tap(By.pkg(APP).text("Display items"))
            listOf("First install time", "Last update time", "Version name").forEach { tap(By.pkg(APP).text(it)) }
            screenshot("dialog")
            answer("Cancel")
            find(By.pkg(APP).text("None selected"))

            tap(By.pkg(APP).text("Display items"))
            listOf("First install time", "Last update time", "Version name").forEach { tap(By.pkg(APP).text(it)) }
            answer("OK")
            find(By.pkg(APP).text("First install time, Last update time, Version name"))
            screenshot("preferences")
            device.pressBack()
            lines.forEach { find(By.pkg(APP).text(it)) }
            screenshot("list")

            shell("am force-stop $APP")
            goHome()
            Thread.sleep(2_000)
            openApp()
            openList(USER_APPS)
            lines.forEach { find(By.pkg(APP).text(it)) }
            screenshot("after-restart")
            openMenu("Preferences")
            tap(By.pkg(APP).text("Display items"))
            tap(By.pkg(APP).text("Last update time"))
            answer("OK")
            find(By.pkg(APP).text("First install time, Version name"))
            device.pressBack()
            find(By.pkg(APP).text(lines[0]))
            assertGone("Still shown: ${lines[1]}", By.pkg(APP).text(lines[1]))
        }

    private fun time(millis: Long) =
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))

    @Test
    fun listsAreSortedAsChosen(): Unit =
        with(aplin) {
            openApp()
            val byName = compareBy<PackageInfo>({ label(it) }, { it.packageName })
            val orders =
                listOf(
                    "Package name" to compareBy { it.packageName },
                    "First install time desc" to compareByDescending<PackageInfo> { it.firstInstallTime }.then(byName),
                    "Last update time desc" to compareByDescending<PackageInfo> { it.lastUpdateTime }.then(byName),
                    "App name" to byName,
                )
            openList(ALL_APPS)
            assertSameApps("App name, at first", installedApps().sortedWith(byName).map { it.packageName }, sharedPackages())
            for ((order, comparator) in orders) {
                openMenu("Preferences")
                tap(By.pkg(APP).text("Sort order"))
                tap(By.pkg(APP).text(order))
                if (order == "Package name") screenshot("dialog")
                answer("OK")
                find(By.pkg(APP).text(order))
                device.pressBack()
                find(By.pkg(APP).text(ALL_APPS))
                screenshot(order.replace(' ', '-'))
                assertSameApps(order, installedApps().sortedWith(comparator).map { it.packageName }, sharedPackages())
                if (order != "Package name") continue
                shell("am force-stop $APP")
                goHome()
                Thread.sleep(2_000)
                openApp()
                openList(ALL_APPS)
                assertSameApps("$order, after a restart", installedApps().sortedWith(comparator).map { it.packageName }, sharedPackages())
            }
        }

    @Test
    fun appCanBeLookedUpOnTheWeb(): Unit =
        with(aplin) {
            offerWebSearch(true)
            openApp()
            hold(By.pkg(APP).text(APP))
            find(By.pkg(instrumentation.context.packageName).text("Aplin $APP"))
            screenshot("from-home")
            openApp()
            openList(ALL_APPS)
            search("YouTube")
            hold(By.pkg(APP).text(YOUTUBE))
            find(By.pkg(instrumentation.context.packageName).text("YouTube $YOUTUBE"))
            screenshot("from-list")
        }

    @Test
    fun missingWebSearchAppIsExplained(): Unit =
        with(aplin) {
            offerWebSearch(false)
            keepMessages(10_000)
            openApp()
            val shown =
                instrumentation.uiAutomation.executeAndWaitForEvent(
                    { hold(By.pkg(APP).text(APP)) },
                    { it.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED && it.packageName == APP },
                    TIMEOUT,
                )
            assertEquals("No web search app is available.", shown.text.first().toString())
            screenshot("message")
            Thread.sleep(8_000) // It must not cover the screens of the next test.
        }

    @OldestAndroid
    @Test
    fun licensesAreShown(): Unit =
        with(aplin) {
            openApp()
            scrollTo(By.pkg(APP).text("Open source licenses"))
            device.waitForIdle()
            tap(By.pkg(APP).text("Open source licenses"))
            find(By.pkg(APP).textStartsWith("androidx.activity:activity:"))
            find(By.pkg(APP).text("Apache License 2.0 / Apache-2.0"))
            screenshot("list")
            tap(By.pkg(APP).text("View full license notices"))
            find(
                By
                    .pkg(
                        APP,
                    ).textStartsWith("Aplin — ${if (APP.endsWith(".foss")) "FOSS" else "PLAY"} release third-party licenses and notices"),
            )
            screenshot("full-text")
            tap(By.pkg(APP).desc("Back"))
            find(By.pkg(APP).text("View full license notices"))
            device.pressBack()
            find(HOME_TITLE)
        }

    @OldestAndroid
    @Test
    fun screenComesBackAfterAndroidClosedTheApp(): Unit =
        with(aplin) {
            openApp()
            openList(ALL_APPS)
            closeInBackground()
            openAppAgain()
            find(By.pkg(APP).text(ALL_APPS))
            assertEquals(installedApps().size, countOnHomeAfterBack(ALL_APPS))
            screenshot("home")
        }

    private fun AplinDevice.countOnHomeAfterBack(list: String): Int {
        screenshot("list")
        device.pressBack()
        find(HOME_TITLE)
        return countOnHome(list)
    }

    @Test
    fun japaneseIsShown(): Unit =
        with(aplin) {
            shell("cmd locale set-app-locales $APP --user 0 --locales ja-JP")
            openAppAgain()
            find(By.pkg(APP).textStartsWith("非システムアプリ ("))
            screenshot("home")
            tap(By.pkg(APP).textStartsWith("非システムアプリ ("))
            find(By.pkg(APP).text("非システムアプリ"))
            tap(By.pkg(APP).desc("その他のオプション"))
            find(By.pkg(APP).text("共有"))
            screenshot("menu")
            tap(By.pkg(APP).text("設定"))
            find(By.pkg(APP).text("選択なし"))
            tap(By.pkg(APP).text("ソート順"))
            find(By.pkg(APP).text("最終更新日時の降順"))
            screenshot("sort-order")
            answer("キャンセル")
            tap(By.pkg(APP).text("表示項目"))
            tap(By.pkg(APP).text("初回インストール日時"))
            answer("OK")
            device.pressBack()
            find(By.pkg(APP).textStartsWith("初回インストール："))
            tap(By.pkg(APP).desc("検索"))
            find(By.pkg(APP).text("アプリ名・パッケージ名で検索する"))
            screenshot("search")
        }

    /** Each of these changes makes Android draw the app again. The person stays on the same screen. */
    @Test
    fun screenStaysWhenTheDeviceChanges(): Unit =
        with(aplin) {
            openApp()
            openList(ALL_APPS)
            search("com.google.android.apps")
            val expected =
                installedApps()
                    .filter {
                        "com.google.android.apps" in it.packageName
                    }.sortedWith(compareBy({ label(it) }, { it.packageName }))
            val names = expected.take(2).map { it.packageName }
            val changes =
                listOf<Triple<String, Int, () -> Unit>>(
                    Triple("unfolded", 2) { unfold() },
                    Triple("unfolded-landscape", 2) { device.setOrientationLandscape() },
                    Triple("folded", 1) {
                        device.setOrientationNatural()
                        fold()
                    },
                    // Wide like the inner display, but not even half as high.
                    Triple("folded-landscape", 2) {
                        device.setOrientationLandscape()
                        waitForLandscape()
                    },
                    Triple("japanese", 1) {
                        device.setOrientationNatural()
                        setLanguage("ja-JP")
                    },
                )
            for ((name, columns, change) in changes) {
                change()
                find(SEARCH_FIELD)
                find(By.pkg(APP).text("com.google.android.apps"))
                val (first, second) = names.map { find(By.pkg(APP).text(it)).visibleBounds }
                val sideBySide = first.top < second.bottom && second.top < first.bottom && first.right <= second.left
                assertEquals("$name: side by side? $first $second", columns == 2, sideBySide)
                screenshot(name)
            }
        }

    @Test
    fun appFollowsTheDarkTheme(): Unit =
        with(aplin) {
            openApp()
            val light = brightness(screenshot("light"))
            setDarkTheme(true)
            find(HOME_TITLE)
            val dark = brightness(screenshot("dark"))
            openList(ALL_APPS)
            screenshot("dark-list")
            assertTrue("Brightness of the background: $light, then $dark", light > 0.8f && dark < 0.1f)
        }

    private fun ignoringCase(text: String) =
        java.util.regex.Pattern
            .compile(text, java.util.regex.Pattern.CASE_INSENSITIVE)

    private companion object {
        // Apps that come with the emulator image.
        const val YOUTUBE = "com.google.android.youtube"
        const val MAPS = "com.google.android.apps.maps"
        const val LAUNCHER = "com.google.android.apps.nexuslauncher"
        val CLEAR = By.pkg(APP).desc("Close Icon")
    }
}
