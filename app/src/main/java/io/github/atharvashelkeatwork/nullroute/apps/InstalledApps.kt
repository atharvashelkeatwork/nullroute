package io.github.atharvashelkeatwork.nullroute.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One launchable app shown in the per-app bypass list. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
)

/** Pure search over the app list, kept separate for JVM unit tests. */
object AppListFilter {

    fun filter(apps: List<InstalledApp>, query: String): List<InstalledApp> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return apps
        return apps.filter { app ->
            app.label.lowercase().contains(needle) ||
                app.packageName.lowercase().contains(needle)
        }
    }
}

/** Loads launcher-visible apps; needs the `<queries>` element in the manifest. */
class InstalledAppsRepository(context: Context) {

    private val appContext = context.applicationContext

    suspend fun loadLaunchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

        resolveInfos.asSequence()
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                if (packageName == appContext.packageName) return@mapNotNull null
                val appInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        packageManager.getApplicationInfo(
                            packageName,
                            PackageManager.ApplicationInfoFlags.of(0),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        packageManager.getApplicationInfo(packageName, 0)
                    }
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                } ?: return@mapNotNull null

                InstalledApp(
                    packageName = packageName,
                    label = packageManager.getApplicationLabel(appInfo).toString(),
                    isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
