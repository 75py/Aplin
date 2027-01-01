package com.nagopy.android.aplin.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.Build
import android.print.PrintManager
import android.provider.Telephony
import android.telecom.TelecomManager
import logcat.LogPriority
import logcat.logcat
import org.xmlpull.v1.XmlPullParser
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.staticProperties

class PackageRepositoryImpl(
    private val context: Context,
    private val packageManager: PackageManager,
) : PackageRepository {
    companion object {
        private val flags =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }

        private const val SETTINGS_PACKAGE = "com.android.settings"
        private const val LIMITED_APP_INFO = "com.android.settings.limited_app_info"
        private const val ANDROID_17 = 37
        private const val EUICC_SERVICE = "android.service.euicc.EuiccService"
        private const val BIND_EUICC_SERVICE = "android.permission.BIND_EUICC_SERVICE"
        private const val WRITE_EMBEDDED_SUBSCRIPTIONS = "android.permission.WRITE_EMBEDDED_SUBSCRIPTIONS"
    }

    override suspend fun loadAll(): List<PackageInfo> {
        // https://cs.android.com/android/platform/superproject/+/master:frameworks/base/packages/SettingsLib/src/com/android/settingslib/applications/ApplicationsState.java;drc=8cb6c27e8e2f171a0d9f9c4580092ebc4ce562fa

        val hiddenModules =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                packageManager
                    .getInstalledModules(0)
                    .map { it.packageName }
                    .toHashSet()
            } else {
                emptySet()
            }
        logcat(LogPriority.VERBOSE) { "loadAll() hiddenmodules = $hiddenModules" }

        val retrieveFlags =
            PackageManager.MATCH_DISABLED_COMPONENTS or
                PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS
        val apps =
            packageManager
                .getInstalledApplications(retrieveFlags)
                .filterNot { hiddenModules.contains(it.packageName) }
                .mapNotNull {
                    logcat(LogPriority.VERBOSE) { "loadAll() ${it.packageName}" }
                    try {
                        packageManager.getPackageInfo(it.packageName, flags)
                    } catch (e: PackageManager.NameNotFoundException) {
                        logcat(LogPriority.WARN) { "error: $e" }
                        null
                    }
                }
        return apps
    }

    override suspend fun loadHomePackageNames(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pkgs =
            packageManager
                .queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName }
        logcat(LogPriority.VERBOSE) { "loadHomePackageNames = $pkgs" }
        return pkgs.toHashSet()
    }

    override suspend fun loadCurrentDefaultHomePackageName(): String? {
        val res =
            packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
        logcat(LogPriority.VERBOSE) { "loadCurrentDefaultHome = ${res?.activityInfo?.applicationInfo?.packageName}" }
        return res?.activityInfo?.applicationInfo?.packageName
    }

    /**
     * Follows getKeepEnabledPackages() of the system settings, in the Android versions that have each condition:
     * https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-16.0.0_r3/src/com/android/settings/applications/ApplicationFeatureProviderImpl.java
     *
     * Not implemented, because apps cannot read them: LocationManager.getExtraLocationControllerPackage and
     * SystemConfigManager.getPreventUserDisablePackages.
     */
    override suspend fun loadKeepEnabledPackageNames(): Set<String> {
        val pkgs = mutableSetOf<String?>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgs += orNull("default dialer") { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }
            pkgs += orNull("default sms") { Telephony.Sms.getDefaultSmsPackage(context) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pkgs += orNull("settings intelligence") { settingsString("config_settingsintelligence_package_name") }
            pkgs += orNull("package installer") { settingsString("config_package_installer_package_name") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pkgs += orNull("euicc") { findEuiccPackageName() }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pkgs += orNull("wellbeing") { systemString("config_systemWellbeing") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // The default of the device, even when another WebView is chosen.
            pkgs += orNull("default webview") { findWebViewPackageName("availableByDefault") }
        }
        logcat(LogPriority.VERBOSE) { "loadKeepEnabledPackageNames = $pkgs" }
        return pkgs.filterNotNull().filter { it.isNotEmpty() }.toSet()
    }

    /**
     * Follows isLimitedAppInfoPackage() of the system settings:
     * https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r2/packages/SettingsLib/src/com/android/settingslib/applications/AppUtils.java
     *
     * Google Play services is in such a module. loadAll() already leaves out the modules of Android itself.
     */
    override fun isInModuleWithFullAppInfo(packageInfo: PackageInfo): Boolean {
        if (Build.VERSION.SDK_INT < ANDROID_17) {
            return false
        }
        val apexPackageName = packageInfo.apexPackageName ?: return false
        return try {
            val apex =
                packageManager.getPackageInfo(
                    apexPackageName,
                    PackageManager.MATCH_APEX or PackageManager.GET_META_DATA,
                )
            apex.applicationInfo?.metaData?.getBoolean(LIMITED_APP_INFO, true) == false
        } catch (e: PackageManager.NameNotFoundException) {
            logcat(LogPriority.VERBOSE) { "isInModuleWithFullAppInfo: $e" }
            false
        }
    }

    private fun orNull(
        name: String,
        load: () -> String?,
    ): String? =
        try {
            load()
        } catch (t: Throwable) {
            logcat(LogPriority.VERBOSE) { "$name: $t" }
            null
        }

    @Suppress("DiscouragedApi")
    private fun settingsString(name: String): String {
        val resources = packageManager.getResourcesForApplication(SETTINGS_PACKAGE)
        return resources.getString(resources.getIdentifier(name, "string", SETTINGS_PACKAGE))
    }

    @Suppress("DiscouragedApi")
    private fun systemString(name: String): String {
        val resources = Resources.getSystem()
        return resources.getString(resources.getIdentifier(name, "string", "android"))
    }

    /** The app that manages eSIMs. */
    private fun findEuiccPackageName(): String? =
        packageManager
            .queryIntentServices(Intent(EUICC_SERVICE), PackageManager.MATCH_SYSTEM_ONLY)
            .filter {
                it.serviceInfo.permission == BIND_EUICC_SERVICE &&
                    it.priority != 0 &&
                    packageManager.checkPermission(WRITE_EMBEDDED_SUBSCRIPTIONS, it.serviceInfo.packageName) ==
                    PackageManager.PERMISSION_GRANTED
            }.maxByOrNull { it.priority }
            ?.serviceInfo
            ?.packageName

    /** The system reads the WebViews of the device from the same file. */
    @Suppress("DiscouragedApi")
    private fun findWebViewPackageName(attribute: String): String? {
        val resources = Resources.getSystem()
        resources.getXml(resources.getIdentifier("config_webview_packages", "xml", "android")).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (
                    xml.eventType == XmlPullParser.START_TAG &&
                    xml.name == "webviewprovider" &&
                    xml.getAttributeValue(null, attribute) == "true"
                ) {
                    return xml.getAttributeValue(null, "packageName")
                }
            }
        }
        return null
    }

    /** Android 10 has no fallback any more, and its settings do not ask for it. */
    override val fallbackWebViewPackageName: String? by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            orNull("fallback webview") { findWebViewPackageName("isFallback") }
        } else {
            null
        }
    }

    override fun loadLabel(applicationInfo: ApplicationInfo): String = applicationInfo.loadLabel(packageManager).toString()

    override fun loadIcon(applicationInfo: ApplicationInfo): Drawable = applicationInfo.loadIcon(packageManager)

    override val systemPackage: PackageInfo? by lazy {
        try {
            packageManager.getPackageInfo("android", flags)
        } catch (t: Throwable) {
            logcat(LogPriority.VERBOSE) { "mSystemPackageInfo: $t" }
            null
        }
    }

    override val permissionControllerPackageName: String? by lazy {
        if (Build.VERSION_CODES.N <= Build.VERSION.SDK_INT) {
            try {
                val v =
                    PackageManager::class
                        .declaredMemberFunctions
                        .firstOrNull {
                            it.name == "getPermissionControllerPackageName"
                        }?.call(packageManager) as? String
                logcat(LogPriority.VERBOSE) { "permissionControllerPackageName = $v" }
                return@lazy v
            } catch (t: Throwable) {
                logcat(LogPriority.VERBOSE) { "permissionControllerPackageName: $t" }
            }
        }
        return@lazy null
    }

    override val servicesSystemSharedLibraryPackageName: String? by lazy {
        if (Build.VERSION_CODES.N <= Build.VERSION.SDK_INT) {
            try {
                val v =
                    PackageManager::class
                        .declaredMemberFunctions
                        .firstOrNull {
                            it.name == "getServicesSystemSharedLibraryPackageName"
                        }?.call(packageManager) as? String
                logcat(LogPriority.VERBOSE) { "servicesSystemSharedLibraryPackageName = $v" }
                return@lazy v
            } catch (t: Throwable) {
                logcat(LogPriority.VERBOSE) { "servicesSystemSharedLibraryPackageName: $t" }
            }
        }
        return@lazy null
    }

    override val sharedSystemSharedLibraryPackageName: String? by lazy {
        if (Build.VERSION_CODES.N <= Build.VERSION.SDK_INT) {
            try {
                val v =
                    PackageManager::class
                        .declaredMemberFunctions
                        .firstOrNull {
                            it.name == "getSharedSystemSharedLibraryPackageName"
                        }?.call(packageManager) as? String
                logcat(LogPriority.VERBOSE) { "sharedSystemSharedLibraryPackageName = $v" }
                return@lazy v
            } catch (t: Throwable) {
                logcat(LogPriority.VERBOSE) { "sharedSystemSharedLibraryPackageName: $t" }
            }
        }
        return@lazy null
    }

    override val printSpoolerPackageName: String? by lazy {
        try {
            val v =
                PrintManager::class
                    .staticProperties
                    .firstOrNull {
                        it.name == "PRINT_SPOOLER_PACKAGE_NAME"
                    }?.call() as? String
            logcat(LogPriority.VERBOSE) { "PRINT_SPOOLER_PACKAGE_NAME = $v" }
            return@lazy v ?: "com.android.printspooler"
        } catch (t: Throwable) {
            logcat(LogPriority.VERBOSE) { "PRINT_SPOOLER_PACKAGE_NAME: $t" }
            return@lazy "com.android.printspooler"
        }
    }

    override val deviceProvisioningPackage: String? by lazy {
        try {
            val r = Resources.getSystem()
            val id = r.getIdentifier("config_deviceProvisioningPackage", "string", "android")
            val v = r.getString(id)
            logcat(LogPriority.VERBOSE) { "deviceProvisioningPackage = $v" }
            return@lazy v
        } catch (t: Throwable) {
            logcat(LogPriority.VERBOSE) { "deviceProvisioningPackage: $t" }
            return@lazy null
        }
    }
}
