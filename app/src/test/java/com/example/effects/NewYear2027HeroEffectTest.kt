package com.example.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NewYear2027HeroEffectTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun computeNewYearCountdown_beforeJan1_returnsRemainingTime() {
        val now = ZonedDateTime.of(2026, 12, 30, 14, 20, 45, 0, zone)
        val state = computeNewYearCountdown(now, targetYear = 2027)

        assertFalse(state.isCelebration)
        assertEquals(1L, state.days)
        assertEquals(9L, state.hours)
        assertEquals(39L, state.minutes)
        assertEquals(15L, state.seconds)
    }

    @Test
    fun computeNewYearCountdown_onAndAfterJan1_switchesToCelebration() {
        val midnight = ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone)
        val later = ZonedDateTime.of(2027, 1, 2, 8, 30, 0, 0, zone)

        val atMidnight = computeNewYearCountdown(midnight, 2027)
        assertTrue(atMidnight.isCelebration)
        assertEquals(0L, atMidnight.days)
        assertEquals(0L, atMidnight.seconds)

        assertTrue(computeNewYearCountdown(later, 2027).isCelebration)
    }

    @Test
    fun shouldActivateNewYear2027Hero_respectsDismissalAndPreview() {
        assertFalse(shouldActivateNewYear2027Hero("season_winter", isPreview = false, dismissedNewYearYear = 0))
        assertTrue(shouldActivateNewYear2027Hero("new_year", isPreview = false, dismissedNewYearYear = 0))
        assertFalse(shouldActivateNewYear2027Hero("new_year", isPreview = false, dismissedNewYearYear = 2027))
        // Previewing New Year from Settings still works after dismissal
        assertTrue(shouldActivateNewYear2027Hero("new_year", isPreview = true, dismissedNewYearYear = 2027))
        // Previous year dismissal never hides 2027
        assertTrue(shouldActivateNewYear2027Hero("new_year", isPreview = false, dismissedNewYearYear = 2026))
    }
}
