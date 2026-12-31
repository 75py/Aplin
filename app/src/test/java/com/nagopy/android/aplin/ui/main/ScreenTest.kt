package com.nagopy.android.aplin.ui.main

import com.nagopy.android.aplin.domain.model.PackageModel
import com.nagopy.android.aplin.domain.model.PackagesModel
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenTest {
    // As in the app, Screen.find() comes first. Screen.appListScreens holds null for a screen that was used before it.
    private val unknownScreen = Screen.find("no such route")

    private val packagesModel =
        PackagesModel(
            disableablePackages = createApps("disableable"),
            disabledPackages = createApps("disabled"),
            userPackages = createApps("user"),
            allPackages = createApps("all"),
        )

    @Test
    fun find_returnsTheScreenOfTheRoute() {
        // Two screens with the same route would open the wrong one.
        val screens = listOf(Screen.Top, Screen.Preferences) + Screen.appListScreens

        screens.forEach { assertSame(it, Screen.find(it.route)) }
    }

    @Test
    fun find_withoutKnownRoute_returnsTop() {
        assertSame(Screen.Top, unknownScreen)
        assertSame(Screen.Top, Screen.find(null))
    }

    @Test
    fun appListScreens_areInTheOrderOfTheHomeScreen() {
        assertEquals(
            listOf(Screen.UserAppList, Screen.DisableableAppList, Screen.DisabledAppList, Screen.AllAppList),
            Screen.appListScreens,
        )
    }

    @Test
    fun getAppList_returnsTheListOfTheScreen() {
        assertEquals(packagesModel.userPackages, Screen.UserAppList.getAppList(packagesModel, ""))
        assertEquals(packagesModel.disableablePackages, Screen.DisableableAppList.getAppList(packagesModel, ""))
        assertEquals(packagesModel.disabledPackages, Screen.DisabledAppList.getAppList(packagesModel, ""))
        assertEquals(packagesModel.allPackages, Screen.AllAppList.getAppList(packagesModel, ""))
    }

    @Test
    fun getAppList_narrowsTheListByTheSearchText() {
        Screen.appListScreens.forEach { screen ->
            val found = screen.getAppList(packagesModel, "Atlas")

            assertEquals(screen.route, listOf("Atlas"), found.map { it.label })
        }
    }

    private fun createApps(list: String) =
        listOf(
            PackageModel("com.example.$list.a", "Atlas", mockk(), true, 0L, 0L, null),
            PackageModel("com.example.$list.b", "Browser", mockk(), true, 0L, 0L, null),
        )
}
