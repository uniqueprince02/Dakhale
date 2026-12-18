package com.example.effects

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import com.example.model.HomeEffectQuality
import com.example.ui.components.GlassAccessibilityPrefs
import com.example.ui.components.HomeCardEffectsSettingsCard
import com.example.ui.screens.OpenFilesHeroCard
import com.example.ui.screens.SettingsScreen
import com.example.viewmodel.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeSeasonalEffectsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun heroCard_rendersWinterDiwaliAndOffModesKeepingPickersClickable() {
        var singleClicked = 0
        var multipleClicked = 0
        val diwaliTheme = requireNotNull(SeasonalThemeCatalog.findById("diwali"))

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaterialTheme {
                OpenFilesHeroCard(
                    isDark = false,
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
                    resolvedTheme = ResolvedHomeTheme(
                        theme = diwaliTheme,
                        greetingText = "Happy Diwali"
                    ),
                    isEffectVisible = true,
                    onOpenSingle = { singleClicked++ },
                    onOpenMultiple = { multipleClicked++ }
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(850L)
        composeRule.onNodeWithTag("home_open_any_document_card").assertIsDisplayed()
        composeRule.onNodeWithText("Open any document").assertIsDisplayed()
        composeRule.onNodeWithTag("home_seasonal_greeting_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("home_open_single_button").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("home_open_multiple_button").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(1, singleClicked)
        assertEquals(1, multipleClicked)
    }

    @Test
    fun heroCard_hidesGreetingChipSafelyAtLargeFontScaleWhileKeepingButtonsVisible() {
        val holiTheme = requireNotNull(SeasonalThemeCatalog.findById("holi"))

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2.0f)) {
                MaterialTheme {
                    OpenFilesHeroCard(
                        isDark = true,
                        a11y = GlassAccessibilityPrefs(
                            reduceMotion = true,
                            reduceTransparency = false,
                            isPowerSaveMode = true
                        ),
                        powerProfile = EffectPowerProfile(
                            isThermallyThrottled = false,
                            isPowerSave = true,
                            effectiveLightMode = true
                        ),
                        resolvedTheme = ResolvedHomeTheme(
                            theme = holiTheme,
                            greetingText = "Happy Holi"
                        ),
                        isEffectVisible = true,
                        onOpenSingle = {},
                        onOpenMultiple = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Greeting chip hides cleanly at 200% font scale so buttons stay visible and unclipped
        assertTrue(composeRule.onAllNodesWithTag("home_seasonal_greeting_chip").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("home_open_single_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_open_multiple_button").assertIsDisplayed()
    }

    @Test
    fun settingsCard_opensPreviewGalleryAndTriggers15SecondPreview() {
        var previewRequestedThemeId: String? = null
        var toggledMoreFestivals: Boolean? = null

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    HomeCardEffectsSettingsCard(
                        settings = AppSettings(homeEffectMode = HomeEffectMode.AUTO),
                        isDark = false,
                        a11y = GlassAccessibilityPrefs(
                            reduceMotion = true,
                            reduceTransparency = false,
                            isPowerSaveMode = false
                        ),
                        accent = MaterialTheme.colorScheme.primary,
                        debugOverrideDateIso = null,
                        onSetMode = {},
                        onSetSeasonsEnabled = {},
                        onSetNationalDaysEnabled = {},
                        onSetFestivalsEnabled = {},
                        onSetMoreFestivalsEnabled = { toggledMoreFestivals = it },
                        onSetGreetingEnabled = {},
                        onSetQuality = {},
                        onPinTheme = {},
                        onPreviewThemeOnHome = { previewRequestedThemeId = it },
                        onSetDebugDateOverride = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_effects_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_effects_more_festivals_switch")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, toggledMoreFestivals)

        composeRule.onNodeWithTag("settings_effects_preview_themes_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_preview_gallery_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_gallery_list")
            .performScrollToNode(hasTestTag("preview_theme_season_winter"))
        composeRule.onNodeWithTag("preview_theme_season_winter").performClick()
        composeRule.waitForIdle()
        assertEquals("season_winter", previewRequestedThemeId)
    }

    @Test
    fun settingsScreen_hidesHomeCardEffectsUntilThreeTapsOnThemeSectionWithNoHints() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel(app)

        composeRule.setContent {
            MaterialTheme {
                SettingsScreen(
                    mainVm = vm,
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitForIdle()

        // Hidden by default and no hint/mention anywhere in Settings
        assertTrue(composeRule.onAllNodesWithTag("settings_home_effects_card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Home card effects", ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("3 tap", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("triple", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

        // 1st and 2nd taps keep it hidden
        composeRule.onNodeWithTag("settings_theme_section").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("settings_home_effects_card").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("settings_theme_section").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("settings_home_effects_card").fetchSemanticsNodes().isEmpty())

        // 3rd tap reveals Home card effects card cleanly
        composeRule.onNodeWithTag("settings_theme_section").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_effects_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Home card effects").assertIsDisplayed()
    }
}
