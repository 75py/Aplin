package com.nagopy.android.aplin.ui.main

import com.nagopy.android.aplin.domain.model.PackageModel
import com.nagopy.android.aplin.domain.model.PackagesModel
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class AppCategoryTest {
    private val messages = createPackageModel("com.example.sms", "Messages")
    private val maps = createPackageModel("com.example.Maps", "Atlas")
    private val apps = listOf(messages, maps)
    private val packagesModel = PackagesModel(apps, apps, apps, apps)
    private val categories = listOf(AppCategory.User, AppCategory.Disableable, AppCategory.Disabled, AppCategory.All)

    @Test
    fun getAppList_returnsTheListOfTheCategory() {
        val lists = categories.associateWith { listOf(createPackageModel(it.javaClass.name, "")) }
        val model =
            PackagesModel(
                userPackages = lists.getValue(AppCategory.User),
                disableablePackages = lists.getValue(AppCategory.Disableable),
                disabledPackages = lists.getValue(AppCategory.Disabled),
                allPackages = lists.getValue(AppCategory.All),
            )

        categories.forEach { assertEquals(lists[it], it.getAppList(model, "")) }
    }

    @Test
    fun getAppList_ignoresTheCaseOfTheLabel() {
        listOf("messages", "MESSAGES", "Messages").forEach { assertFound(it, messages) }
    }

    @Test
    fun getAppList_ignoresTheCaseOfThePackageName() {
        listOf("example.maps", "EXAMPLE.MAPS").forEach { assertFound(it, maps) }
    }

    @Test
    fun getAppList_withoutSearchText_returnsAll() {
        assertFound("", messages, maps)
    }

    @Test
    fun getAppList_withUnknownText_returnsNothing() {
        assertFound("no such app")
    }

    private fun assertFound(
        searchText: String,
        vararg expected: PackageModel,
    ) = categories.forEach { assertEquals(expected.toList(), it.getAppList(packagesModel, searchText)) }

    private fun createPackageModel(
        packageName: String,
        label: String,
    ) = PackageModel(packageName, label, mockk(), true, 0L, 0L, null)
}
