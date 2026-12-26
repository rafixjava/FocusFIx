package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockDecisionEngineTest {

    private val policy = ProtectedPackagePolicy(
        selfPackageName = "com.aistudio.focuslock.qxvrmk",
        launcherPackages = setOf("com.launcher.home"),
        dialerPackages = setOf("com.phone.dialer"),
        smsPackages = setOf("com.sms.app"),
        emergencyPackages = setOf("com.sos.app"),
        settingsPackages = setOf("com.android.settings"),
    )

    private val oneMin = 60_000L
    private val socialPkg = "com.example.social"
    private val notesPkg = "com.example.notes"

    private fun snapshot(
        primary: String?,
        active: Set<String>,
        usages: Map<String, Long>,
    ): UsageSnapshot = UsageSnapshot(
        windowStartMs = 0L,
        windowEndMs = 120_000L,
        primaryForegroundPackage = primary,
        activeForegroundPackages = active,
        usageByPackageMs = usages,
        eventCount = 4,
    )

    @Test
    fun `blocks when usage reaches or exceeds limit`() {
        val snap = snapshot(socialPkg, setOf(socialPkg), mapOf(socialPkg to oneMin))
        val decision = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(decision is BlockDecision.Block)
        val block = decision as BlockDecision.Block
        assertEquals(socialPkg, block.packageName)
        assertEquals(oneMin, block.usedMs)
        assertEquals(3_600_000L, block.millisUntilReset)
    }

    @Test
    fun `allows when usage is under limit`() {
        val snap = snapshot(socialPkg, setOf(socialPkg), mapOf(socialPkg to 59_000L))
        val decision = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(decision is BlockDecision.Allow)
        assertNull((decision as BlockDecision.Allow).revokedPermissionMessage)
    }

    @Test
    fun `never blocks protected apps even if present in limits map`() {
        val protectedOnes = listOf(
            "com.aistudio.focuslock.qxvrmk",
            "com.launcher.home",
            "com.phone.dialer",
            "com.sms.app",
            "com.sos.app",
            "com.android.settings",
            "com.android.systemui",
        )
        for (pkg in protectedOnes) {
            val snap = snapshot(pkg, setOf(pkg), mapOf(pkg to 5 * oneMin))
            val decision = BlockDecisionEngine.evaluate(
                snapshot = snap,
                limitsByPackageMs = mapOf(pkg to oneMin),
                policy = policy,
                isScreenInteractive = true,
                hasUsageAccess = true,
                hasOverlayPermission = true,
                millisUntilReset = 3_600_000L,
            )
            assertTrue("Expected $pkg to never be blocked", decision is BlockDecision.Allow)
        }
    }

    @Test
    fun `blocks limited app in split screen even when allowed app is primary`() {
        val snap = snapshot(
            primary = notesPkg,
            active = setOf(notesPkg, socialPkg),
            usages = mapOf(notesPkg to 5 * oneMin, socialPkg to 2 * oneMin),
        )
        val decision = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(decision is BlockDecision.Block)
        assertEquals(socialPkg, (decision as BlockDecision.Block).packageName)
    }

    @Test
    fun `allows on Home or allowed app and re-blocks when reopened`() {
        val limits = mapOf(socialPkg to oneMin)
        val onHome = BlockDecisionEngine.evaluate(
            snapshot = snapshot("com.launcher.home", setOf("com.launcher.home"), mapOf(socialPkg to oneMin)),
            limitsByPackageMs = limits,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(onHome is BlockDecision.Allow)

        val reopened = BlockDecisionEngine.evaluate(
            snapshot = snapshot(socialPkg, setOf(socialPkg), mapOf(socialPkg to oneMin)),
            limitsByPackageMs = limits,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(reopened is BlockDecision.Block)
    }

    @Test
    fun `does not block when screen is off or at midnight reset`() {
        val snap = snapshot(socialPkg, setOf(socialPkg), mapOf(socialPkg to oneMin))
        val screenOff = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = false,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(screenOff is BlockDecision.Allow)

        val midnight = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 0L,
        )
        assertTrue(midnight is BlockDecision.Allow)
    }

    @Test
    fun `fails safely and reports revoked permission message when limits exist`() {
        val snap = snapshot(socialPkg, setOf(socialPkg), mapOf(socialPkg to oneMin))
        val noUsage = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = false,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(noUsage is BlockDecision.Allow)
        assertNotNull((noUsage as BlockDecision.Allow).revokedPermissionMessage)

        val noOverlay = BlockDecisionEngine.evaluate(
            snapshot = snap,
            limitsByPackageMs = mapOf(socialPkg to oneMin),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = false,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(noOverlay is BlockDecision.Allow)
        assertNotNull((noOverlay as BlockDecision.Allow).revokedPermissionMessage)
    }

    @Test
    fun `no revoked warning emitted when no limits are configured`() {
        val decision = BlockDecisionEngine.evaluate(
            snapshot = null,
            limitsByPackageMs = emptyMap(),
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = false,
            hasOverlayPermission = false,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(decision is BlockDecision.Allow)
        assertNull((decision as BlockDecision.Allow).revokedPermissionMessage)
    }
}
