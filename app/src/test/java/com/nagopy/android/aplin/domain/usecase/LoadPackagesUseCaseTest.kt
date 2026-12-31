package com.nagopy.android.aplin.domain.usecase

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.nagopy.android.aplin.data.repository.PackageRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadPackagesUseCaseTest {
    @Test
    fun execute_putsEachAppInItsLists() {
        val system = createPackageInfo("system", isSystem = true)
        val disabled = createPackageInfo("disabled", isSystem = true, isEnabled = false)
        val user = createPackageInfo("user", isSystem = false)
        val keepEnabled = setOf("keep")
        val repository = mockk<PackageRepository>(relaxed = true)
        coEvery { repository.loadAll() } returns listOf(user, system, disabled)
        coEvery { repository.loadHomePackageNames() } returns setOf("home")
        coEvery { repository.loadCurrentDefaultHomePackageName() } returns "home"
        coEvery { repository.loadKeepEnabledPackageNames() } returns keepEnabled
        every { repository.loadLabel(any()) } answers { firstArg<ApplicationInfo>().packageName }
        val categorize = mockk<CategorizePackageUseCase>()
        every { categorize.isBundled(any()) } answers { firstArg<PackageInfo>() != user }
        // Every value that was read must reach the rules.
        every { categorize.isDisableable(any(), any(), any(), any()) } returns false
        every { categorize.isDisableable(system, setOf("home"), "home", keepEnabled) } returns true

        val packages = runBlocking { LoadPackagesUseCase(repository, categorize).execute() }

        assertEquals(listOf("system"), packages.disableablePackages.map { it.packageName })
        assertEquals(listOf("disabled"), packages.disabledPackages.map { it.packageName })
        assertEquals(listOf("user"), packages.userPackages.map { it.packageName })
        assertEquals(listOf("disabled", "system", "user"), packages.allPackages.map { it.packageName })
    }

    private fun createPackageInfo(
        name: String,
        isSystem: Boolean,
        isEnabled: Boolean = true,
    ) = PackageInfo().apply {
        packageName = name
        applicationInfo =
            ApplicationInfo().apply {
                packageName = name
                enabled = isEnabled
                flags = if (isSystem) ApplicationInfo.FLAG_SYSTEM else 0
            }
    }
}
