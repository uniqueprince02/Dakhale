package com.example.effects

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import com.example.model.SeasonScheduleMode
import com.example.ui.components.GlassAccessibilityPrefs
import com.example.ui.screens.OpenFilesHeroCard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FourSeasonSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun seasonScheduleModes_resolveAllFourSeasonsCleanly() {
        val date = LocalDate.of(2026, 7, 1) // Monsoon on calendar
        assertEquals(
            "season_monsoon",
            SeasonalThemeEngine.resolveSeasonTheme(date, 10, SeasonScheduleMode.CALENDAR).id
        )

        val hourlyIds = (0 until 4).map { h ->
            SeasonalThemeEngine.resolveSeasonTheme(date, h, SeasonScheduleMode.ROTATE_HOURLY).id
        }.toSet()
        assertEquals(
            setOf("season_winter", "season_summer", "season_monsoon", "season_autumn"),
            hourlyIds
        )

        val dailyIds = (0L until 4L).map { offset ->
            SeasonalThemeEngine.resolveSeasonTheme(date.plusDays(offset), 12, SeasonScheduleMode.ROTATE_DAILY).id
        }.toSet()
        assertEquals(
            setOf("season_winter", "season_summer", "season_monsoon", "season_autumn"),
            dailyIds
        )
    }

    @Test
    fun legacyAppSettingsJson_decodesWithSafeFourSeasonDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<AppSettings>("""{"schemaVersion":10,"homeEffectMode":"AUTO"}""")
        assertEquals(HomeEffectMode.AUTO, decoded.homeEffectMode)
        assertEquals(SeasonScheduleMode.CALENDAR, decoded.homeSeasonScheduleMode)
    }

    @Test
    fun summerController_cyclesAllFiveActivitiesWithConfigurableDurationAndRandomAppearances() {
        val controller = SummerSceneController(
            seed = 42L,
            durationScale = 0.55f
        )
        val seen = mutableSetOf<SummerActivity>()
        val signatures = mutableSetOf<Int>()

        repeat(1600) {
            seen.add(controller.currentActivity)
            controller.actors.filter { it.active }.forEach { actor ->
                signatures.add(actor.appearance.outfitSignature)
            }
            controller.update(0.1f)
            if (seen.size == SummerActivity.entries.size) return@repeat
        }

        // Advance through at least one full bag cycle to verify all 5 activities run
        var steps = 0
        while (seen.size < SummerActivity.entries.size && steps < 4000) {
            controller.update(0.1f)
            seen.add(controller.currentActivity)
            steps++
        }
        assertEquals(SummerActivity.entries.toSet(), seen)
        assertTrue("Expected varied character outfits", signatures.size >= 3)
        assertTrue("Expected no NaN actor positions", controller.actors.all { !it.x.isNaN() && !it.y.isNaN() })
    }

    @Test
    fun monsoonController_cyclesAllSixActivitiesAndTriggersRainLightningAndSplashes() {
        val controller = MonsoonSceneController(
            seed = 108L,
            durationScale = 0.5f
        )
        val seen = mutableSetOf<MonsoonActivity>()
        var sawLightning = false
        var sawActiveRipple = false

        var steps = 0
        while ((seen.size < MonsoonActivity.entries.size || !sawLightning || !sawActiveRipple) && steps < 5000) {
            controller.update(0.1f)
            seen.add(controller.currentActivity)
            if (controller.lightningAlpha > 0.1f) sawLightning = true
            if (controller.ripples.any { it.active }) sawActiveRipple = true
            steps++
        }

        assertEquals(MonsoonActivity.entries.toSet(), seen)
        assertTrue("Expected lightning flash during monsoon simulation", sawLightning)
        assertTrue("Expected puddle ripples during monsoon rain", sawActiveRipple)

        // Verify puddle jumping spawns splash droplets
        controller.startActivity(MonsoonActivity.PUDDLE_JUMPING)
        var sawSplash = false
        repeat(180) {
            controller.update(0.05f)
            if (controller.splashes.any { it.active }) sawSplash = true
        }
        assertTrue("Expected puddle splash particles when kids jump", sawSplash)
    }

    @Test
    fun autumnController_cyclesAllFourActivitiesWithFallingLeaves() {
        val controller = AutumnSceneController(seed = 7L, durationScale = 0.5f)
        val seen = mutableSetOf<AutumnActivity>()
        var steps = 0
        while (seen.size < AutumnActivity.entries.size && steps < 4000) {
            controller.update(0.1f)
            seen.add(controller.currentActivity)
            steps++
        }
        assertEquals(AutumnActivity.entries.toSet(), seen)
        assertTrue(controller.leaves.all { !it.x.isNaN() && !it.y.isNaN() })
    }

    @Test
    fun heroCard_transitionsAcrossAllFourSeasonsKeepingButtonsClickableAndDismissible() {
        val seasons = listOf(
            "season_summer" to "summer_world_dismiss_button",
            "season_monsoon" to "monsoon_world_dismiss_button",
            "season_autumn" to "autumn_world_dismiss_button",
            "season_winter" to "winter_frozen_dismiss_button",
            "season_summer" to "summer_world_dismiss_button"
        )
        var activeTheme by mutableStateOf(requireNotNull(SeasonalThemeCatalog.findById(seasons.first().first)))
        var openClicks = 0

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaterialTheme {
                OpenFilesHeroCard(
                    isDark = true,
                    a11y = GlassAccessibilityPrefs(
                        reduceMotion = false,
                        reduceTransparency = false,
                        isPowerSaveMode = false
                    ),
                    powerProfile = EffectPowerProfile(
                        isThermallyThrottled = false,
                        isPowerSave = false,
                        effectiveLightMode = false
                    ),
                    resolvedTheme = ResolvedHomeTheme(theme = activeTheme),
                    isEffectVisible = true,
                    seasonActivityDurationScale = 0.55f,
                    onOpenSingle = { openClicks++ },
                    onOpenMultiple = {}
                )
            }
        }

        seasons.forEach { (themeId, dismissTag) ->
            activeTheme = requireNotNull(SeasonalThemeCatalog.findById(themeId))
            composeRule.mainClock.advanceTimeBy(3_000L)
            composeRule.onNodeWithTag(dismissTag).assertIsDisplayed()
            composeRule.onNodeWithTag("home_open_single_button").assertIsDisplayed().performClick()
            composeRule.mainClock.advanceTimeByFrame()
        }
        assertEquals(seasons.size, openClicks)

        // Dismiss active Summer overlay cleanly
        composeRule.onNodeWithTag("summer_world_dismiss_button").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        assertTrue(composeRule.onAllNodesWithTag("summer_world_dismiss_button").fetchSemanticsNodes().isEmpty())
    }
}
