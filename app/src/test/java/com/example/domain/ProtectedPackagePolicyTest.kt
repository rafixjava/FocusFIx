package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedPackagePolicyTest {

    private val policy = ProtectedPackagePolicy(
        selfPackageName = "com.aistudio.focuslock.qxvrmk",
        launcherPackages = setOf("com.google.android.apps.nexuslauncher"),
        dialerPackages = setOf("com.custom.dialer"),
        smsPackages = setOf("com.custom.sms"),
        emergencyPackages = setOf("com.custom.sos"),
        settingsPackages = setOf("com.android.settings"),
    )

    @Test
    fun `never blocks self launcher phone sms emergency or settings`() {
        assertTrue(policy.isProtected("com.aistudio.focuslock.qxvrmk"))
        assertTrue(policy.isProtected("com.google.android.apps.nexuslauncher"))
        assertTrue(policy.isProtected("com.custom.dialer"))
        assertTrue(policy.isProtected("com.custom.sms"))
        assertTrue(policy.isProtected("com.custom.sos"))
        assertTrue(policy.isProtected("com.android.settings"))
        assertTrue(policy.isProtected("com.android.systemui"))
        assertEquals("FocusLock", policy.categoryLabelFor("com.aistudio.focuslock.qxvrmk"))
        assertEquals("Emergency", policy.categoryLabelFor("com.custom.sos"))
    }

    @Test
    fun `allows regular user apps to be tracked and limited`() {
        assertFalse(policy.isProtected("com.instagram.android"))
        assertFalse(policy.isProtected("com.zhiliaoapp.musically"))
        assertFalse(policy.isProtected("com.google.android.youtube"))
    }
}
