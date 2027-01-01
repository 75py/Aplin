package com.nagopy.android.aplin.domain.usecase

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.nagopy.android.aplin.data.repository.DevicePolicyRepository
import com.nagopy.android.aplin.data.repository.PackageRepository
import java.lang.reflect.Field

class CategorizePackageUseCase(
    private val packageRepository: PackageRepository,
    private val devicePolicyRepository: DevicePolicyRepository,
) {
    private val systemPackageSignatures: List<String> by lazy {
        getSignatureStrings(packageRepository.systemPackage)
    }

    private fun isSystemPackage(packageInfo: PackageInfo?): Boolean =
        packageInfo != null &&
            (
                isThisASystemPackage(packageInfo) ||
                    packageInfo.packageName == packageRepository.permissionControllerPackageName ||
                    packageInfo.packageName == packageRepository.servicesSystemSharedLibraryPackageName ||
                    packageInfo.packageName == packageRepository.sharedSystemSharedLibraryPackageName ||
                    packageInfo.packageName == packageRepository.printSpoolerPackageName ||
                    packageInfo.packageName == packageRepository.deviceProvisioningPackage
            )

    private fun getSignatureStrings(packageInfo: PackageInfo?): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo?.signingInfo?.let { signingInfo ->
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners.map { sig -> sig.toCharsString() }
                } else {
                    signingInfo.signingCertificateHistory.map { sig -> sig.toCharsString() }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            packageInfo?.signatures?.map { sig -> sig.toCharsString() }
        } ?: emptyList()

    private fun isThisASystemPackage(packageInfo: PackageInfo?): Boolean {
        val signatures = getSignatureStrings(packageInfo)
        return systemPackageSignatures == signatures
    }

    fun isBundled(packageInfo: PackageInfo): Boolean {
        val flags = packageInfo.applicationInfo?.flags
        if (flags == null) {
            return false
        }
        return flags and ApplicationInfo.FLAG_SYSTEM > 0
    }

    fun isDisableable(
        packageInfo: PackageInfo,
        homePackages: Set<String>,
        currentDefaultHomePackageName: String?,
        keepEnabledPackageNames: Set<String> = emptySet(),
    ): Boolean {
        // The system settings show no button at all for these.
        if (isPartOfApex(packageInfo) && !packageRepository.isInModuleWithFullAppInfo(packageInfo)) {
            return false
        }

        val isBundled = isBundled(packageInfo)
        var enabled = true
        if (isBundled) {
            enabled = handleDisableable(packageInfo, homePackages, keepEnabledPackageNames)
        } else {
            // not system app
            return false
        }

        if (isBundled && devicePolicyRepository.packageHasActiveAdmins(packageInfo.packageName)) {
            enabled = false
        }

        // 不完全な再現
        if (devicePolicyRepository.isProfileOrDeviceOwner(packageInfo.packageName)) {
            enabled = false
        }

        // Android itself switches this one on when no other WebView is available.
        if (packageInfo.packageName == packageRepository.fallbackWebViewPackageName) {
            enabled = false
        }

        if (enabled && homePackages.contains(packageInfo.packageName)) {
            if (isBundled) {
                enabled = false
            } else {
                if (homePackages.size == 1) {
                    enabled = false
                } else {
                    if (currentDefaultHomePackageName == packageInfo.packageName) {
                        enabled = false
                    }
                }
            }
        }

        // not implemented: hasBaseUserRestriction

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            packageInfo.applicationInfo?.isResourceOverlay == true
        ) {
            if (isBundled) {
                enabled = false
            } else {
                // not implemented
            }
        }

        return enabled
    }

    /**
     * Whether the app is delivered inside a system module (APEX), like isMainlineModule() of the system settings:
     * https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r3/packages/SettingsLib/src/com/android/settingslib/applications/AppUtils.java
     *
     * The path does not depend on the device: Android itself mounts every module below /apex, and the
     * settings of Android 11 to 14 look at this path, too. Android 15 added an API for it.
     */
    private fun isPartOfApex(packageInfo: PackageInfo): Boolean =
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && packageInfo.apexPackageName != null) ||
            packageInfo.applicationInfo?.sourceDir?.startsWith("/apex/") == true

    private fun handleDisableable(
        packageInfo: PackageInfo,
        homePackages: Set<String>,
        keepEnabledPackageNames: Set<String>,
    ): Boolean {
        var disableable = false
        if (
            homePackages.contains(packageInfo.packageName) || isSystemPackage(packageInfo)
        ) {
            // Disable button for core system applications.
        } else if (packageInfo.applicationInfo?.enabled == true && !isDisabledUntilUsed(packageInfo)) {
            val packageName = packageInfo.applicationInfo?.packageName
            disableable = !keepEnabledPackages.contains(packageName) && !keepEnabledPackageNames.contains(packageName)
        } else {
            disableable = true
        }
        return disableable
    }

    private val enabledSettingField: Field? by lazy {
        try {
            ApplicationInfo::class.java.getDeclaredField("enabledSetting").apply {
                isAccessible = true
            }
        } catch (t: Throwable) {
            null
        }
    }

    private fun isDisabledUntilUsed(packageInfo: PackageInfo): Boolean {
        val enabledSetting = enabledSettingField?.get(packageInfo.applicationInfo)
        return enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
    }

    /**
     * Apps that the settings of some devices keep enabled, although no rule that Aplin can read says so.
     * Prefer a rule in PackageRepository.loadKeepEnabledPackageNames: names differ between devices and versions.
     */
    private val keepEnabledPackages =
        buildSet {
            // LocationManager.getExtraLocationControllerPackage, which apps cannot call
            add("com.google.android.gms.location.history")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Pixel 3a and the emulator, Android 12
                add("com.google.android.ims")
                add("com.google.android.inputmethod.latin")
                add("com.google.android.packageinstaller")
            }
            // SO-02K, Android 8.0
            // 発信者名表示プロバイダー
            add("com.sonyericsson.providers.cnap")
            // 連絡先
            add("com.sonymobile.android.contacts")
            // 遠隔初期化
            add("com.nttdocomo.android.wipe")
            // 電話
            add("com.sonymobile.android.dialer")
        }
}
