package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageEventProcessorTest {

    private val midnight = 1_700_000_000_000L
    private val min = 60_000L

    @Test
    fun `session crossing midnight is clipped to current day`() {
        val events = listOf(
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight - 10 * min),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_PAUSED, midnight + 15 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 20 * min,
        )

        assertEquals(15 * min, snapshot.usageByPackageMs["com.social.feed"])
        assertNull(snapshot.primaryForegroundPackage)
    }

    @Test
    fun `split screen tracks both resumed apps simultaneously`() {
        val events = listOf(
            RawUsageEvent("com.video.app", UsageEventKind.ACTIVITY_RESUMED, midnight + 1 * min),
            RawUsageEvent("com.chat.app", UsageEventKind.ACTIVITY_RESUMED, midnight + 2 * min),
            RawUsageEvent("com.video.app", UsageEventKind.ACTIVITY_PAUSED, midnight + 6 * min),
            RawUsageEvent("com.chat.app", UsageEventKind.ACTIVITY_PAUSED, midnight + 7 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 10 * min,
        )

        assertEquals(5 * min, snapshot.usageByPackageMs["com.video.app"])
        assertEquals(5 * min, snapshot.usageByPackageMs["com.chat.app"])
    }

    @Test
    fun `screen off and reboot close active sessions without ghost usage`() {
        val events = listOf(
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 1 * min),
            RawUsageEvent("android", UsageEventKind.DEVICE_SHUTDOWN, midnight + 4 * min),
            RawUsageEvent("android", UsageEventKind.DEVICE_STARTUP, midnight + 120 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 130 * min,
        )

        assertEquals(3 * min, snapshot.usageByPackageMs["com.social.feed"])
        assertTrue(snapshot.activeForegroundPackages.isEmpty())
    }

    @Test
    fun `screen non interactive stops open session accurately`() {
        val events = listOf(
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 1 * min),
            RawUsageEvent("android", UsageEventKind.SCREEN_NON_INTERACTIVE, midnight + 5 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 60 * min,
            screenCurrentlyInteractive = false,
        )

        assertEquals(4 * min, snapshot.usageByPackageMs["com.social.feed"])
        assertNull(snapshot.primaryForegroundPackage)
    }

    @Test
    fun `switching activities within same app preserves continuous session`() {
        val events = listOf(
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 1 * min, "MainActivity"),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 3 * min, "DetailActivity"),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_PAUSED, midnight + 3 * min, "MainActivity"),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_PAUSED, midnight + 8 * min, "DetailActivity"),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 10 * min,
        )

        assertEquals(7 * min, snapshot.usageByPackageMs["com.social.feed"])
    }

    @Test
    fun `ongoing foreground session counts up to windowEnd and identifies primary app`() {
        val events = listOf(
            RawUsageEvent("com.video.app", UsageEventKind.ACTIVITY_RESUMED, midnight + 2 * min),
            RawUsageEvent("com.chat.app", UsageEventKind.ACTIVITY_RESUMED, midnight + 4 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 10 * min,
            screenCurrentlyInteractive = true,
        )

        assertEquals("com.chat.app", snapshot.primaryForegroundPackage)
        assertEquals(setOf("com.video.app", "com.chat.app"), snapshot.activeForegroundPackages)
        assertEquals(8 * min, snapshot.usageByPackageMs["com.video.app"])
        assertEquals(6 * min, snapshot.usageByPackageMs["com.chat.app"])
    }

    @Test
    fun `clock backward events after windowEnd are ignored without crashing`() {
        val events = listOf(
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 2 * min),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_PAUSED, midnight + 5 * min),
            RawUsageEvent("com.social.feed", UsageEventKind.ACTIVITY_RESUMED, midnight + 99 * min),
        )

        val snapshot = UsageEventProcessor.processEvents(
            events = events,
            windowStartMs = midnight,
            windowEndMs = midnight + 10 * min,
        )

        assertEquals(3 * min, snapshot.usageByPackageMs["com.social.feed"])
    }
}
