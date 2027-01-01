package com.nagopy.android.aplin.data.repository

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.drawable.Drawable

interface PackageRepository {
    suspend fun loadAll(): List<PackageInfo>

    suspend fun loadHomePackageNames(): Set<String>

    suspend fun loadCurrentDefaultHomePackageName(): String?

    /** The apps that the system settings keep enabled for now, such as the current phone app. */
    suspend fun loadKeepEnabledPackageNames(): Set<String>

    /** Whether the app is inside a system module (APEX) that asks the settings to show its apps like any other app. */
    fun isInModuleWithFullAppInfo(packageInfo: PackageInfo): Boolean

    fun loadLabel(applicationInfo: ApplicationInfo): String

    fun loadIcon(applicationInfo: ApplicationInfo): Drawable

    val systemPackage: PackageInfo?

    val permissionControllerPackageName: String?

    val servicesSystemSharedLibraryPackageName: String?

    val sharedSystemSharedLibraryPackageName: String?

    val printSpoolerPackageName: String?

    val deviceProvisioningPackage: String?

    val fallbackWebViewPackageName: String?
}
