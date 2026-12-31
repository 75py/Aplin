package com.nagopy.android.aplin.domain.usecase

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.drawable.Drawable
import com.nagopy.android.aplin.data.repository.PackageRepository
import com.nagopy.android.aplin.domain.model.PackageModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** What each app in the lists carries. Which list an app is in is a matter of [CategorizePackageUseCase]. */
class LoadedPackageDetailsTest {
    private val repository = mockk<PackageRepository>(relaxed = true)

    @Test
    fun execute_carriesEveryDetailOfTheApp() {
        val info = ApplicationInfo().apply { enabled = false }
        val icon = mockk<Drawable>()
        every { repository.loadLabel(info) } returns "Atlas"
        every { repository.loadIcon(info) } returns icon

        val packages =
            loadAll(
                PackageInfo().apply {
                    packageName = "com.example.maps"
                    applicationInfo = info
                    firstInstallTime = 1L
                    lastUpdateTime = 2L
                    versionName = "3.0"
                },
            )

        assertEquals(listOf(PackageModel("com.example.maps", "Atlas", icon, false, 1L, 2L, "3.0")), packages)
    }

    @Test
    fun execute_skipsAPackageWithoutApplicationInfo() {
        val packages =
            loadAll(
                PackageInfo().apply { packageName = "no.application" },
                PackageInfo().apply {
                    packageName = "com.example.maps"
                    applicationInfo = ApplicationInfo()
                },
            )

        assertEquals(listOf("com.example.maps"), packages.map { it.packageName })
    }

    private fun loadAll(vararg packages: PackageInfo): List<PackageModel> {
        coEvery { repository.loadAll() } returns packages.toList()
        return runBlocking { LoadPackagesUseCase(repository, mockk(relaxed = true)).execute() }.allPackages
    }
}
