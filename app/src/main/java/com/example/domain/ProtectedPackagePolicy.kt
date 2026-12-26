package com.example.domain

/**
 * Guarantee that essential system apps and FocusLock itself can never be blocked.
 * Dynamic sets are populated via scoped <queries> intents at runtime — no
 * QUERY_ALL_PACKAGES permission is required.
 */
data class ProtectedPackagePolicy(
    val selfPackageName: String,
    val launcherPackages: Set<String> = emptySet(),
    val dialerPackages: Set<String> = emptySet(),
    val smsPackages: Set<String> = emptySet(),
    val emergencyPackages: Set<String> = emptySet(),
    val settingsPackages: Set<String> = emptySet(),
) {
    private val coreProtectedPackages: Set<String> = buildSet {
        add(selfPackageName)
        addAll(DEFAULT_SYSTEM_SAFE_PACKAGES)
        addAll(launcherPackages)
        addAll(dialerPackages)
        addAll(smsPackages)
        addAll(emergencyPackages)
        addAll(settingsPackages)
    }

    fun isProtected(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        return packageName in coreProtectedPackages
    }

    fun protectedCount(): Int = coreProtectedPackages.size

    fun categoryLabelFor(packageName: String): String? = when {
        packageName == selfPackageName -> "FocusLock"
        packageName in emergencyPackages || packageName == "com.android.emergency" -> "Emergency"
        packageName in dialerPackages || packageName == "com.android.phone" || packageName == "com.android.server.telecom" -> "Phone"
        packageName in smsPackages -> "Messages"
        packageName in launcherPackages -> "Home launcher"
        packageName in settingsPackages || packageName == "com.android.settings" -> "Settings"
        packageName in DEFAULT_SYSTEM_SAFE_PACKAGES -> "System"
        else -> null
    }

    companion object {
        val DEFAULT_SYSTEM_SAFE_PACKAGES: Set<String> = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.android.incallui",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging",
        )
    }
}
