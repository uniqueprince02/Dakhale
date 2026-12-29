package com.example.ui.components

import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class NewYear2027CardLogicTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun computeNewYearCountdown_beforeJan1_returnsRemainingTime() {
        val now = ZonedDateTime.of(2026, 12, 29, 22, 30, 15, 0, zone)
        val state = computeNewYearCountdown(now, targetYear = 2027)

        assertFalse(state.isCelebration)
        assertEquals(2027, state.targetYear)
        assertEquals(2L, state.days)
        assertEquals(1L, state.hours)
        assertEquals(29L, state.minutes)
        assertEquals(45L, state.seconds)
    }

    @Test
    fun computeNewYearCountdown_onAndAfterJan1_switchesToCelebration() {
        val midnight = ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone)
        val after = ZonedDateTime.of(2027, 1, 2, 12, 0, 0, 0, zone)

        assertTrue(computeNewYearCountdown(midnight, 2027).isCelebration)
        assertEquals(0L, computeNewYearCountdown(midnight, 2027).seconds)
        assertTrue(computeNewYearCountdown(after, 2027).isCelebration)
    }

    @Test
    fun shouldShowNewYear2027Card_respectsWindowDismissalAndPreview() {
        val autoSettings = AppSettings(
            homeEffectMode = HomeEffectMode.AUTO,
            homeEffectFestivalsEnabled = true,
            dismissedNewYearYear = 0
        )

        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2026, 12, 28), autoSettings, null))
        assertTrue(shouldShowNewYear2027Card(LocalDate.of(2026, 12, 29), autoSettings, null))
        assertTrue(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 1), autoSettings, null))
        assertTrue(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 2), autoSettings, null))
        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 3), autoSettings, null))

        val dismissed = autoSettings.copy(dismissedNewYearYear = 2027)
        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2026, 12, 31), dismissed, null))
        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 1), dismissed, null))
        // Explicit 15s preview still works even after dismissal
        assertTrue(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 1), dismissed, "new_year"))

        val off = autoSettings.copy(homeEffectMode = HomeEffectMode.OFF)
        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 1), off, null))

        val festivalsDisabled = autoSettings.copy(homeEffectFestivalsEnabled = false)
        assertFalse(shouldShowNewYear2027Card(LocalDate.of(2027, 1, 1), festivalsDisabled, null))

        val pinned = autoSettings.copy(
            homeEffectMode = HomeEffectMode.PINNED,
            homePinnedThemeId = "new_year"
        )
        assertTrue(shouldShowNewYear2027Card(LocalDate.of(2027, 5, 10), pinned, null))
    }
}
