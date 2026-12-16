package com.nexo.core.diagnostics

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.AppInfoProvider

/** Lee la información de la aplicación instalada directamente del PackageManager. */
class AndroidAppInfoProvider(context: Context) : AppInfoProvider {

    private val appContext = context.applicationContext
    private val cached: AppInfo by lazy { readAppInfo() }

    override val appInfo: AppInfo get() = cached

    private fun readAppInfo(): AppInfo {
        var versionName = "desconocida"
        var versionCode = 0L
        var debuggable = false
        var label = "NEXO"
        try {
            val packageInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            versionName = packageInfo.versionName ?: versionName
            versionCode = packageInfo.longVersionCode
            val applicationInfo = appContext.applicationInfo
            debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            label = appContext.packageManager.getApplicationLabel(applicationInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            // Se conservan los valores por defecto.
        } catch (_: Exception) {
            // Se conservan los valores por defecto.
        }

        return AppInfo(
            appName = label,
            packageName = appContext.packageName,
            versionName = versionName,
            versionCode = versionCode,
            debuggable = debuggable,
            coreVersion = NexoCore.VERSION,
            moduleApiVersion = NexoCore.MODULE_API_VERSION,
        )
    }
}
