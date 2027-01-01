package com.nagopy.android.aplin.domain.usecase

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import com.nagopy.android.aplin.data.repository.DevicePolicyRepository
import com.nagopy.android.aplin.data.repository.PackageRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CategorizePackageUseCaseTest {
    private lateinit var packageRepository: PackageRepository
    private lateinit var devicePolicyRepository: DevicePolicyRepository
    private lateinit var categorizePackageUseCase: CategorizePackageUseCase

    @Before
    fun setUp() {
        // As on a real device, Android itself has a signature that differs from the one of the apps.
        packageRepository = mockk(relaxed = true)
        every { packageRepository.systemPackage } returns createPackageInfo("android").signedWith("system")
        devicePolicyRepository = mockk()
        every { devicePolicyRepository.packageHasActiveAdmins(any()) } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner(any()) } returns false
        categorizePackageUseCase =
            CategorizePackageUseCase(
                packageRepository,
                devicePolicyRepository,
            )
    }

    @Test
    fun isBundled_withSystemFlag_returnsTrue() {
        val packageInfo = createPackageInfo("com.example.test")
        packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM

        val result = categorizePackageUseCase.isBundled(packageInfo)

        assertTrue(result)
    }

    @Test
    fun isBundled_withoutSystemFlag_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.test")
        packageInfo.applicationInfo!!.flags = 0

        val result = categorizePackageUseCase.isBundled(packageInfo)

        assertFalse(result)
    }

    @Test
    fun isBundled_withNullApplicationInfo_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.test")
        packageInfo.applicationInfo = null

        val result = categorizePackageUseCase.isBundled(packageInfo)

        assertFalse(result)
    }

    @Test
    fun isDisableable_withNonBundledApp_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.userapp")
        packageInfo.applicationInfo!!.flags = 0 // Not system app

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                emptySet(),
                null,
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withBundledAppAndActiveAdmins_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.systemapp")
        packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.systemapp") } returns true
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.systemapp") } returns false

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                emptySet(),
                null,
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withProfileOrDeviceOwner_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.systemapp")
        packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.systemapp") } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.systemapp") } returns true

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                emptySet(),
                null,
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withHomePackageAsBundled_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.launcher")
        packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.launcher") } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.launcher") } returns false

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                setOf("com.example.launcher"),
                null,
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withSingleHomePackageAsDefault_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.launcher")
        packageInfo.applicationInfo!!.flags = 0 // Not bundled

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.launcher") } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.launcher") } returns false

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                // Only one home package
                setOf("com.example.launcher"),
                "com.example.launcher",
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withMultipleHomePackagesAsCurrentDefault_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.launcher1")
        packageInfo.applicationInfo!!.flags = 0 // Not bundled

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.launcher1") } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.launcher1") } returns false

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                // Multiple home packages
                setOf("com.example.launcher1", "com.example.launcher2"),
                // This package is the current default
                "com.example.launcher1",
            )

        assertFalse(result)
    }

    @Test
    fun isDisableable_withUserHomePackageThatIsNotDefault_returnsFalse() {
        val packageInfo = createPackageInfo("com.example.launcher1")
        packageInfo.applicationInfo!!.flags = 0 // Not bundled
        packageInfo.applicationInfo!!.enabled = true

        every { devicePolicyRepository.packageHasActiveAdmins("com.example.launcher1") } returns false
        every { devicePolicyRepository.isProfileOrDeviceOwner("com.example.launcher1") } returns false

        val result =
            categorizePackageUseCase.isDisableable(
                packageInfo,
                // Multiple home packages
                setOf("com.example.launcher1", "com.example.launcher2"),
                // Different package is the current default
                "com.example.launcher2",
            )

        // Apps that did not come with the device can be uninstalled, not disabled.
        assertFalse(result)
    }

    @Test
    fun isBundled_withSystemFlagAndUpdatedSystemApp_returnsTrue() {
        val packageInfo = createPackageInfo("com.example.systemapp")
        packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP

        val result = categorizePackageUseCase.isBundled(packageInfo)

        assertTrue(result)
    }

    @Test
    fun isDisableable_withOrdinaryBundledApp_returnsTrue() {
        assertTrue(isDisableable(createBundledApp()))
    }

    @Test
    fun isDisableable_withAppInsideApex_returnsFalse() {
        assertFalse(isDisableable(createBundledApp("/apex/com.android.example/app/Example/Example.apk")))
    }

    @Test
    fun isDisableable_withDisabledAppInsideApex_returnsFalse() {
        val packageInfo = createBundledApp("/apex/com.android.example/app/Example/Example.apk")
        packageInfo.applicationInfo!!.enabled = false

        assertFalse(isDisableable(packageInfo))
    }

    @Test
    fun isDisableable_withAppInsideApexThatAsksForFullAppInfo_returnsTrue() {
        val packageInfo = createBundledApp("/apex/com.android.example/app/Example/Example.apk")
        every { packageRepository.isInModuleWithFullAppInfo(packageInfo) } returns true

        assertTrue(isDisableable(packageInfo))
        // The other rules still count.
        assertFalse(isDisableable(packageInfo, setOf(packageInfo.packageName)))
    }

    @Test
    fun isDisableable_withApexOnlyInTheMiddleOfThePath_returnsTrue() {
        assertTrue(isDisableable(createBundledApp("/product/app/apex/Example.apk")))
    }

    @Test
    fun isDisableable_withAppThatSettingsKeepEnabled_returnsFalse() {
        val packageInfo = createBundledApp()

        assertFalse(isDisableable(packageInfo, setOf(packageInfo.packageName)))
    }

    @Test
    fun isDisableable_withKeptAppThatIsAlreadyDisabled_returnsTrue() {
        val packageInfo = createBundledApp()
        packageInfo.applicationInfo!!.enabled = false

        // Its button says "Enable" and can be tapped.
        assertTrue(isDisableable(packageInfo, setOf(packageInfo.packageName)))
    }

    @Test
    fun isDisableable_withPlatformSignature_returnsFalse() {
        assertFalse(isDisableable(createBundledApp().signedWith("system")))
    }

    @Test
    fun isDisableable_withPackagesThatAndroidNeeds_returnsFalse() {
        val packageInfo = createBundledApp()
        listOf<PackageRepository.() -> String?>(
            { permissionControllerPackageName },
            { servicesSystemSharedLibraryPackageName },
            { sharedSystemSharedLibraryPackageName },
            { printSpoolerPackageName },
            { deviceProvisioningPackage },
            { fallbackWebViewPackageName },
        ).forEach { name ->
            every { packageRepository.name() } returns packageInfo.packageName
            assertFalse(isDisableable(packageInfo))
            every { packageRepository.name() } returns "another"
            assertTrue(isDisableable(packageInfo))
        }
    }

    @Test
    fun isDisableable_withAppsOnTheFixedList_returnsFalse() {
        // No emulator has the apps of Sony and docomo, so only this test notices when one of them is missing.
        listOf(
            "com.google.android.gms.location.history",
            "com.sonyericsson.providers.cnap",
            "com.sonymobile.android.contacts",
            "com.nttdocomo.android.wipe",
            "com.sonymobile.android.dialer",
        ).forEach { name ->
            val packageInfo = createPackageInfo(name)
            packageInfo.applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM

            assertFalse(name, isDisableable(packageInfo))
        }
    }

    private fun isDisableable(
        packageInfo: PackageInfo,
        keepEnabledPackageNames: Set<String> = emptySet(),
    ): Boolean = categorizePackageUseCase.isDisableable(packageInfo, emptySet(), null, keepEnabledPackageNames)

    private fun createBundledApp(path: String = "/product/app/Example/Example.apk"): PackageInfo =
        createPackageInfo("com.example.systemapp").apply {
            applicationInfo!!.flags = ApplicationInfo.FLAG_SYSTEM
            applicationInfo!!.sourceDir = path
        }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signedWith(name: String): PackageInfo {
        val signature = mockk<Signature>()
        every { signature.toCharsString() } returns name
        signatures = arrayOf(signature)
        return this
    }

    private fun createPackageInfo(packageName: String): PackageInfo {
        val packageInfo = PackageInfo()
        packageInfo.packageName = packageName
        packageInfo.applicationInfo = ApplicationInfo()
        packageInfo.signedWith("app")
        packageInfo.applicationInfo!!.packageName = packageName
        packageInfo.applicationInfo!!.enabled = true
        return packageInfo
    }
}
