package com.example.data.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import com.example.domain.InstalledAppInfo
import com.example.domain.ProtectedPackagePolicy
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers installed launchable apps and essential protected system apps
 * using strictly scoped <queries> intents — no QUERY_ALL_PACKAGES permission.
 */
class InstalledAppsProvider(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val labelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedPolicy: ProtectedPackagePolicy? = null

    fun getProtectedPolicy(forceRefresh: Boolean = false): ProtectedPackagePolicy {
        if (!forceRefresh) {
            cachedPolicy?.let { return it }
        }
        val launchers = queryPackages(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
        )
        val dialers = queryPackages(Intent(Intent.ACTION_DIAL))
        val smsApps = queryPackages(
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        )
        val emergencyApps = queryPackages(Intent("android.intent.action.CALL_EMERGENCY"))
        val settingsApps = queryPackages(Intent(Settings.ACTION_SETTINGS))

        val policy = ProtectedPackagePolicy(
            selfPackageName = context.packageName,
            launcherPackages = launchers,
            dialerPackages = dialers,
            smsPackages = smsApps,
            emergencyPackages = emergencyApps,
            settingsPackages = settingsApps,
        )
        cachedPolicy = policy
        return policy
    }

    fun getLaunchableApps(): List<InstalledAppInfo> {
        val policy = getProtectedPolicy()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (_: RuntimeException) {
            emptyList()
        }
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                labelCache[pkg] = label
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isProtected = policy.isProtected(pkg),
                    protectedReason = policy.categoryLabelFor(pkg),
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun resolveLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        labelCache[packageName]?.let { return it }
        val resolved = try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        val finalLabel = resolved ?: prettifyPackageName(packageName)
        labelCache[packageName] = finalLabel
        return finalLabel
    }

    private fun queryPackages(intent: Intent): Set<String> {
        return try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: RuntimeException) {
            emptySet()
        }
    }

    private fun prettifyPackageName(packageName: String): String {
        val segment = packageName.substringAfterLast('.').ifBlank { packageName }
        return segment.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
