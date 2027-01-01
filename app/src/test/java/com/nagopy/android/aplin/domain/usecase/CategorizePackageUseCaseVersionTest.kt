package com.nagopy.android.aplin.domain.usecase

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Build
import com.nagopy.android.aplin.data.repository.DevicePolicyRepository
import com.nagopy.android.aplin.data.repository.PackageRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field

/** The rules that only count on newer Android versions. In unit tests, Android says that its version is 0. */
class CategorizePackageUseCaseVersionTest {
    private val repository = mockk<PackageRepository>(relaxed = true)
    private val policy =
        mockk<DevicePolicyRepository>().also {
            every { it.packageHasActiveAdmins(any()) } returns false
            every { it.isProfileOrDeviceOwner(any()) } returns false
        }

    private val originalSdk = Build.VERSION.SDK_INT

    @After
    fun tearDown() {
        setSdk(originalSdk)
    }

    @Test
    fun android9_usesTheSigningCertificateHistory() {
        setSdk(28)
        every { repository.systemPackage } returns app("android").signed("system")
        assertFalse(isDisableable(app().signed("system")))
        assertTrue(isDisableable(app().signed("app")))
    }

    @Test
    fun android9_withSeveralSigners_usesAllOfThem() {
        setSdk(28)
        every { repository.systemPackage } returns app("android").signed("a", "b")
        assertFalse(isDisableable(app().signed("a", "b")))
        assertTrue(isDisableable(app().signed("a", "c")))
    }

    @Test
    fun android12_keepsMoreAppsEnabled() {
        every { repository.systemPackage } returns app("android").signed("system")
        setSdk(30)
        assertTrue(isDisableable(app("com.google.android.ims").signed("app")))
        setSdk(31)
        listOf("com.google.android.ims", "com.google.android.inputmethod.latin", "com.google.android.packageinstaller")
            .forEach { assertFalse(it, isDisableable(app(it).signed("app"))) }
    }

    @Test
    fun android15_asksAndroidWhetherTheAppIsInAnApex() {
        every { repository.systemPackage } returns app("android").signed("system")
        setSdk(35)
        val inApex = app().signed("app")
        every { inApex.apexPackageName } returns "com.android.example"
        assertFalse(isDisableable(inApex))
        assertTrue(isDisableable(app().signed("app")))
    }

    @Test
    fun android10_leavesOutResourceOverlays() {
        every { repository.systemPackage } returns app("android").signed("system")
        setSdk(29)
        val overlay = app().signed("app")
        every { overlay.applicationInfo!!.isResourceOverlay } returns true
        assertFalse(isDisableable(overlay))
        assertTrue(isDisableable(app().signed("app")))
    }

    private fun isDisableable(info: PackageInfo) = CategorizePackageUseCase(repository, policy).isDisableable(info, emptySet(), null)

    private fun app(name: String = "com.example.app") =
        spyk(PackageInfo()).apply {
            every { apexPackageName } returns null
            packageName = name
            applicationInfo =
                spyk(ApplicationInfo()).apply {
                    every { isResourceOverlay } returns false
                    packageName = name
                    enabled = true
                    flags = ApplicationInfo.FLAG_SYSTEM
                    sourceDir = "/product/app/a.apk"
                }
        }

    private fun PackageInfo.signed(vararg names: String) =
        apply {
            val all = names.map { n -> mockk<Signature>().also { every { it.toCharsString() } returns n } }.toTypedArray()
            signingInfo =
                mockk<SigningInfo>().also {
                    every { it.hasMultipleSigners() } returns (all.size > 1)
                    // The list that must not be used has other contents.
                    every { it.apkContentsSigners } returns if (all.size > 1) all else emptyArray()
                    every { it.signingCertificateHistory } returns if (all.size > 1) emptyArray() else all
                }
        }

    /** The field is final, so normal reflection cannot change it. */
    private fun setSdk(version: Int) {
        val type = Class.forName("sun.misc.Unsafe")
        val unsafe = type.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val field = Build.VERSION::class.java.getField("SDK_INT")
        val base = type.getMethod("staticFieldBase", Field::class.java).invoke(unsafe, field)
        val offset = type.getMethod("staticFieldOffset", Field::class.java).invoke(unsafe, field)
        type.getMethod("putInt", Any::class.java, Long::class.java, Int::class.java).invoke(unsafe, base, offset, version)
    }
}
