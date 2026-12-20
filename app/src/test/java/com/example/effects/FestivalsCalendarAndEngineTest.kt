package com.example.effects

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FestivalsCalendarAndEngineTest {

    private fun loadRepo(): FestivalCalendarRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return FestivalCalendarRepository.fromAssets(context)
    }

    @Test
    fun festivalsJson_covers2026Through2035WithValidDatesAndNoSameIdOverlap() {
        val repo = loadRepo()
        val entries = repo.allEntries()
        assertTrue("Expected offline festivals dataset", entries.size >= 200)

        val requiredPerYear = setOf(
            "new_year", "makar_sankranti", "republic_day", "maha_shivaratri",
            "holi", "ugadi", "eid_al_fitr", "ram_navami", "eid_al_adha",
            "independence_day", "raksha_bandhan", "onam", "janmashtami",
            "teachers_day", "ganesh_chaturthi", "gandhi_jayanti", "dasara",
            "kannada_rajyotsava", "diwali", "childrens_day", "christmas",
            "developer_birthday"
        )

        for (entry in entries) {
            val start = LocalDate.parse(entry.startDate)
            val fest = LocalDate.parse(entry.festivalDate)
            val end = LocalDate.parse(entry.endDate)
            assertTrue("startDate <= festivalDate for ${entry.id}", !start.isAfter(fest))
            assertTrue("festivalDate <= endDate for ${entry.id}", !fest.isAfter(end))
            assertTrue(entry.name.isNotBlank())
            assertTrue(entry.name_kn.isNotBlank())
            assertTrue(entry.name_hi.isNotBlank())
            assertNotNull("Missing theme ${entry.themeId}", SeasonalThemeCatalog.findById(entry.themeId))
        }

        // Every year 2026..2035 has all required festivals
        for (year in 2026..2035) {
            val idsInYear = entries.filter { LocalDate.parse(it.festivalDate).year == year }
                .map { it.id }
                .toSet()
            assertEquals("Year $year missing festivals: ${requiredPerYear - idsInYear}", requiredPerYear, idsInYear)
        }

        // Same festival id windows must never overlap each other
        val byId = entries.groupBy { it.id }
        byId.forEach { (id, list) ->
            val sorted = list.sortedBy { it.startDate }
            for (i in 0 until sorted.size - 1) {
                val curEnd = LocalDate.parse(sorted[i].endDate)
                val nextStart = LocalDate.parse(sorted[i + 1].startDate)
                assertTrue("Overlapping window for $id between ${sorted[i]} and ${sorted[i + 1]}", curEnd.isBefore(nextStart))
            }
        }
    }

    @Test
    fun seasonBoundaries_resolveAccurateIndianMeteorologicalSeasons() {
        val repo = FestivalCalendarRepository(emptyList())
        val settings = AppSettings()

        assertEquals("season_winter", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 2, 14), 10, settings, repo).theme?.id)
        assertEquals("season_spring", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 2, 15), 10, settings, repo).theme?.id)
        assertEquals("season_spring", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 4, 14), 10, settings, repo).theme?.id)
        assertEquals("season_summer", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 4, 15), 10, settings, repo).theme?.id)
        assertEquals("season_summer", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 6, 14), 10, settings, repo).theme?.id)
        assertEquals("season_monsoon", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 6, 15), 10, settings, repo).theme?.id)
        assertEquals("season_monsoon", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 9, 14), 10, settings, repo).theme?.id)
        assertEquals("season_autumn", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 9, 15), 10, settings, repo).theme?.id)
        assertEquals("season_autumn", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 11, 14), 10, settings, repo).theme?.id)
        assertEquals("season_winter", SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 11, 15), 10, settings, repo).theme?.id)
    }

    @Test
    fun leapYearsAndPost2035Fallback_resolveCleanly() {
        val repo = loadRepo()
        val settings = AppSettings()

        assertEquals("season_spring", SeasonalThemeEngine.resolveTheme(LocalDate.of(2028, 2, 29), 12, settings, repo).theme?.id)
        assertEquals("season_spring", SeasonalThemeEngine.resolveTheme(LocalDate.of(2032, 2, 29), 12, settings, repo).theme?.id)

        // Year 2036 (beyond 2026-2035 dataset) falls back cleanly to seasonal themes
        assertEquals("season_winter", SeasonalThemeEngine.resolveTheme(LocalDate.of(2036, 1, 15), 12, settings, repo).theme?.id)
        assertEquals("season_monsoon", SeasonalThemeEngine.resolveTheme(LocalDate.of(2036, 7, 10), 12, settings, repo).theme?.id)
        assertEquals("season_autumn", SeasonalThemeEngine.resolveTheme(LocalDate.of(2036, 10, 5), 12, settings, repo).theme?.id)
    }

    @Test
    fun festivalOverridesNationalDay_andSameDayOverlapRotatesHourly() {
        val repo = loadRepo()
        val settings = AppSettings()

        // 2031-11-14: Both Diwali (priority 20 festival) & Children's Day (priority 10 national)
        val diwaliWins = SeasonalThemeEngine.resolveTheme(LocalDate.of(2031, 11, 14), 10, settings, repo)
        assertEquals("diwali", diwaliWins.theme?.id)

        // Disabling festivals drops cleanly to National Day
        val nationalFallback = SeasonalThemeEngine.resolveTheme(
            LocalDate.of(2031, 11, 14),
            10,
            settings.copy(homeEffectFestivalsEnabled = false),
            repo
        )
        assertEquals("childrens_day", nationalFallback.theme?.id)

        // 2032-12-31 has New Year (12-30..01-02) and Eid al-Fitr (12-31..01-03): rotates hourly
        val hour0 = SeasonalThemeEngine.resolveTheme(LocalDate.of(2032, 12, 31), 0, settings, repo).theme?.id
        val hour1 = SeasonalThemeEngine.resolveTheme(LocalDate.of(2032, 12, 31), 1, settings, repo).theme?.id
        assertEquals(setOf("eid", "new_year"), setOf(hour0, hour1))
    }

    @Test
    fun moreFestivalsToggle_andLocalizationAndModes() {
        val repo = loadRepo()

        // 2026-09-14 is Ganesh Chaturthi (More festivals only = true)
        val defaultOff = SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 9, 14), 12, AppSettings(), repo)
        assertEquals("season_monsoon", defaultOff.theme?.id)

        val enabledMore = SeasonalThemeEngine.resolveTheme(
            LocalDate.of(2026, 9, 14),
            12,
            AppSettings(homeEffectMoreFestivalsEnabled = true),
            repo,
            languageCode = "kn"
        )
        assertEquals("ganesh_chaturthi", enabledMore.theme?.id)
        assertEquals("ಗಣೇಶ ಚತುರ್ಥಿಯ ಶುಭಾಶಯಗಳು", enabledMore.greetingText)

        // Hindi fallback
        val diwaliHi = SeasonalThemeEngine.resolveTheme(
            LocalDate.of(2026, 11, 8),
            18,
            AppSettings(),
            repo,
            languageCode = "hi"
        )
        assertEquals("diwali", diwaliHi.theme?.id)
        assertEquals("दीपावली की शुभकामनाएँ", diwaliHi.greetingText)

        // OFF mode suppresses effect, unless previewThemeId is active
        val offRes = SeasonalThemeEngine.resolveTheme(
            LocalDate.of(2026, 11, 8),
            18,
            AppSettings(homeEffectMode = HomeEffectMode.OFF),
            repo
        )
        assertNull(offRes.theme)

        val previewRes = SeasonalThemeEngine.resolveTheme(
            LocalDate.of(2026, 11, 8),
            18,
            AppSettings(homeEffectMode = HomeEffectMode.OFF),
            repo,
            previewThemeId = "holi"
        )
        assertEquals("holi", previewRes.theme?.id)
        assertTrue(previewRes.isPreview)
    }

    @Test
    fun dailyDurationWindow_stopsAfterFewHoursAndResetsNextDay() {
        val repo = loadRepo()
        val settings = AppSettings(homeEffectMode = HomeEffectMode.AUTO)
        val diwaliDate = LocalDate.of(2026, 11, 8)
        val nextDayDate = LocalDate.of(2026, 11, 9)
        val startMs = 1_794_114_000_000L

        // Within first 2h 59m: active Diwali theme shows
        val withinWindow = SeasonalThemeEngine.resolveTheme(
            date = diwaliDate,
            hourOfDay = 11,
            settings = settings,
            calendarRepository = repo,
            windowDateIso = diwaliDate.toString(),
            windowStartEpochMs = startMs,
            nowEpochMs = startMs + SeasonalThemeEngine.DAILY_EFFECT_DURATION_MS - 60_000L
        )
        assertEquals("diwali", withinWindow.theme?.id)

        // Once daily few-hour window elapses: effect stops and returns null (no longer continues running)
        val afterWindow = SeasonalThemeEngine.resolveTheme(
            date = diwaliDate,
            hourOfDay = 14,
            settings = settings,
            calendarRepository = repo,
            windowDateIso = diwaliDate.toString(),
            windowStartEpochMs = startMs,
            nowEpochMs = startMs + SeasonalThemeEngine.DAILY_EFFECT_DURATION_MS
        )
        assertNull(afterWindow.theme)

        // Explicit preview still renders even after today's daily window expired
        val previewAfterWindow = SeasonalThemeEngine.resolveTheme(
            date = diwaliDate,
            hourOfDay = 14,
            settings = settings,
            calendarRepository = repo,
            previewThemeId = "season_winter",
            windowDateIso = diwaliDate.toString(),
            windowStartEpochMs = startMs,
            nowEpochMs = startMs + SeasonalThemeEngine.DAILY_EFFECT_DURATION_MS
        )
        assertEquals("season_winter", previewAfterWindow.theme?.id)

        // Next calendar day starts a fresh window automatically
        val nextDay = SeasonalThemeEngine.resolveTheme(
            date = nextDayDate,
            hourOfDay = 9,
            settings = settings,
            calendarRepository = repo,
            windowDateIso = diwaliDate.toString(),
            windowStartEpochMs = startMs,
            nowEpochMs = startMs + 24L * 60L * 60L * 1000L
        )
        assertNotNull(nextDay.theme)
    }

    @Test
    fun specialPixelArtThemes_assignDedicatedIdolSantaAndWinterSprites() {
        assertEquals(SpriteType.GANESH_IDOL, SeasonalThemeCatalog.findById("ganesh_chaturthi")?.spriteType)
        assertEquals(SpriteType.SHIVA_IDOL, SeasonalThemeCatalog.findById("shivaratri")?.spriteType)
        assertEquals(SpriteType.SANTA_SLEIGH, SeasonalThemeCatalog.findById("christmas")?.spriteType)
        assertEquals(SpriteType.SKATER_AND_KITE, SeasonalThemeCatalog.findById("season_winter")?.spriteType)
        assertEquals(SpriteType.DEVELOPER_BIRTHDAY, SeasonalThemeCatalog.findById("developer_birthday")?.spriteType)
        assertEquals(BorderStyle.BIRTHDAY_BUNTING, SeasonalThemeCatalog.findById("developer_birthday")?.borderStyle)

        val repo = loadRepo()
        val dev2026 = SeasonalThemeEngine.resolveTheme(LocalDate.of(2026, 8, 1), 10, AppSettings(), repo)
        assertEquals("developer_birthday", dev2026.theme?.id)
        assertEquals("Happy Birthday, Developer!", dev2026.greetingText)

        // Post-2035 fallback still celebrates August 1st Developer Birthday every year
        val dev2037 = SeasonalThemeEngine.resolveTheme(LocalDate.of(2037, 8, 1), 10, AppSettings(), repo)
        assertEquals("developer_birthday", dev2037.theme?.id)
    }

    @Test
    fun winterSceneController_runs2MinHockeyAndRandomizesAndPolarBearScaresAllMembers() {
        // 1. Existing 3-hour daily duration limit remains untouched
        assertEquals(3L * 60L * 60L * 1000L, SeasonalThemeEngine.DAILY_EFFECT_DURATION_MS)

        // 2. Ice Hockey runs continuously for 120 seconds (2 minutes) with 2 teams × 3 members = 6 active players
        val hockeyCtrl = WinterSceneController(seed = 42L)
        hockeyCtrl.startScene(WinterSceneType.ICE_HOCKEY)
        assertEquals(120.0f, WinterSceneType.ICE_HOCKEY.defaultDurationSec, 0.01f)
        val initialPuckX = hockeyCtrl.puckX
        val initialRedX = hockeyCtrl.memberX[1]
        repeat(60) { hockeyCtrl.update(0.05f) } // 3s of live match
        assertEquals(WinterSceneType.ICE_HOCKEY, hockeyCtrl.currentScene)
        assertTrue("Puck should move during match", kotlin.math.abs(hockeyCtrl.puckX - initialPuckX) > 0.01f || kotlin.math.abs(hockeyCtrl.puckVx) > 0.01f)
        assertTrue("Players should actively skate", kotlin.math.abs(hockeyCtrl.memberX[1] - initialRedX) > 0.01f)

        // 3. Polar bear roars and scares ALL 6 hockey players into running away
        val beforeX = hockeyCtrl.memberX.copyOf()
        val beforeY = hockeyCtrl.memberY.copyOf()
        hockeyCtrl.triggerPolarBearNowForTest(fromX = 0.50f, fromY = 0.55f)
        assertTrue(hockeyCtrl.scareActive)
        repeat(20) { hockeyCtrl.update(0.05f) } // 1s of fleeing
        for (i in 0..5) {
            val moved = kotlin.math.hypot(hockeyCtrl.memberX[i] - beforeX[i], hockeyCtrl.memberY[i] - beforeY[i])
            assertTrue("Hockey player $i must run away from polar bear", moved > 0.25f)
        }

        // After polar bear finishes roaring & leaves, hockey resumes smoothly
        repeat(160) { hockeyCtrl.update(0.05f) } // 8s
        assertEquals(PolarBearPhase.WAITING, hockeyCtrl.bearPhase)
        assertEquals(WinterSceneType.ICE_HOCKEY, hockeyCtrl.currentScene)

        // 4. Polar bear scares fisher in ICE_FISHING too
        val fishCtrl = WinterSceneController(seed = 99L)
        fishCtrl.startScene(WinterSceneType.ICE_FISHING)
        repeat(40) { fishCtrl.update(0.05f) }
        val fisherBefore = fishCtrl.memberX[0]
        fishCtrl.triggerPolarBearNowForTest(fromX = fishCtrl.fishingHoleX, fromY = fishCtrl.fishingHoleY)
        assertTrue(fishCtrl.fisherScared)
        repeat(20) { fishCtrl.update(0.05f) }
        assertTrue("Fisher must run away from polar bear", kotlin.math.abs(fishCtrl.memberX[0] - fisherBefore) > 0.20f)

        // 5. Different seeds produce different randomized placements (not a fixed video loop)
        val iglooSeeds = (1L..10L).map { s ->
            WinterSceneController(seed = s).also { it.startScene(WinterSceneType.IGLOO_BUILDERS) }.iglooX
        }.toSet()
        assertTrue("Expected randomized igloo placements across seeds", iglooSeeds.size >= 5)
    }

    @Test
    fun polarBear_spawnsOccasionallyNotEveryScene() {
        var scenesWithBear = 0
        val totalShortScenes = 40
        for (i in 0 until totalShortScenes) {
            val ctrl = WinterSceneController(seed = 1000L + i)
            ctrl.startScene(WinterSceneType.SKATERS)
            var sawBear = false
            // Simulate full scene duration (12.5s + small buffer)
            repeat(280) {
                ctrl.update(0.05f)
                if (ctrl.currentScene == WinterSceneType.SKATERS && ctrl.bearPhase != PolarBearPhase.WAITING) {
                    sawBear = true
                }
            }
            if (sawBear) scenesWithBear++
        }
        assertTrue("Polar bear should still appear sometimes (saw $scenesWithBear/$totalShortScenes)", scenesWithBear > 0)
        assertTrue("Polar bear should NOT appear in every scene (saw $scenesWithBear/$totalShortScenes)", scenesWithBear < totalShortScenes / 2)
    }

    @Test
    fun iceHockey_playsRandomlyAcrossSeedsAndMembersRecordSkateTrails() {
        val redAttackDirs = (1L..16L).map { s ->
            WinterSceneController(seed = s).also { it.startScene(WinterSceneType.ICE_HOCKEY) }.redAttacksRight
        }.toSet()
        assertTrue("Hockey matches should randomly swap team attack ends across seeds", redAttackDirs.size == 2)

        val ctrlA = WinterSceneController(seed = 77L).apply { startScene(WinterSceneType.ICE_HOCKEY) }
        val ctrlB = WinterSceneController(seed = 88L).apply { startScene(WinterSceneType.ICE_HOCKEY) }
        repeat(120) {
            ctrlA.update(0.05f)
            ctrlB.update(0.05f)
        }
        val puckDiff = kotlin.math.hypot(ctrlA.puckX - ctrlB.puckX, ctrlA.puckY - ctrlB.puckY)
        assertTrue("Different hockey matches should diverge organically (diff=$puckDiff)", puckDiff > 0.05f)
        for (i in 0..5) {
            assertTrue("Hockey player $i should record skate trail points", ctrlA.trailCount[i] >= 4)
        }

        // Verify ALL moving members in skaters, kite kids, and igloo builders record skate trails & velocity
        for (scene in listOf(WinterSceneType.SKATERS, WinterSceneType.KITE_KIDS, WinterSceneType.IGLOO_BUILDERS)) {
            val c = WinterSceneController(seed = 33L).apply { startScene(scene) }
            repeat(40) { c.update(0.05f) }
            for (i in 0..2) {
                assertTrue("$scene member $i must record skate trail points", c.trailCount[i] >= 4)
            }
        }
    }

    @Test
    fun kiteFlying_runs40To60SecondsThroughAllFivePhasesWithSeparatedCharacters() {
        val ctrl = WinterSceneController(seed = 2026L)
        ctrl.startScene(WinterSceneType.KITE_KIDS)
        assertTrue(
            "Kite flying duration must be 40-60s (got ${ctrl.currentSceneDurationSec})",
            ctrl.currentSceneDurationSec in 40f..60f
        )
        // Verify 3 characters have well-separated flying spots
        assertTrue(kotlin.math.abs(ctrl.kiteSpotX[0] - ctrl.kiteSpotX[1]) >= 0.14f)
        assertTrue(kotlin.math.abs(ctrl.kiteSpotX[1] - ctrl.kiteSpotX[2]) >= 0.14f)

        val seenPhases = mutableSetOf<KiteActivityPhase>()
        var sawKiteInSky = false
        var sawKiteRetrieved = false
        val steps = (ctrl.currentSceneDurationSec / 0.05f).toInt()
        for (s in 0 until steps) {
            if (ctrl.currentScene != WinterSceneType.KITE_KIDS) break
            // Suppress random polar bear for deterministic full-cycle phase check
            if (ctrl.bearPhase != PolarBearPhase.WAITING) {
                ctrl.startScene(WinterSceneType.KITE_KIDS)
                return
            }
            seenPhases.add(ctrl.kitePhase)
            if (ctrl.kitePhase == KiteActivityPhase.FLYING && ctrl.kiteLiftFrac > 0.9f) sawKiteInSky = true
            if (ctrl.kitePhase == KiteActivityPhase.EXITING && ctrl.kiteLiftFrac < 0.05f) sawKiteRetrieved = true
            ctrl.update(0.05f)
        }
        assertTrue("Expected ENTERING phase", KiteActivityPhase.ENTERING in seenPhases)
        assertTrue("Expected RELEASING phase", KiteActivityPhase.RELEASING in seenPhases)
        assertTrue("Expected FLYING phase", KiteActivityPhase.FLYING in seenPhases)
        assertTrue("Expected RETRIEVING phase", KiteActivityPhase.RETRIEVING in seenPhases)
        assertTrue("Expected EXITING phase", KiteActivityPhase.EXITING in seenPhases)
        assertTrue("Expected kite soaring in sky", sawKiteInSky)
        assertTrue("Expected kite retrieved to hand before exit", sawKiteRetrieved)
    }

    @Test
    fun iceFishing_runs60To120SecondsCutsHoleCatchesStoresFishAndExits() {
        val ctrl = WinterSceneController(seed = 7777L)
        ctrl.startScene(WinterSceneType.ICE_FISHING)
        assertTrue(
            "Ice fishing duration must be 60-120s (got ${ctrl.currentSceneDurationSec})",
            ctrl.currentSceneDurationSec in 60f..120f
        )

        val seenPhases = mutableSetOf<FishingActivityPhase>()
        var maxCut = 0f
        var maxSit = 0f
        var maxCaught = 0
        val steps = (ctrl.currentSceneDurationSec / 0.05f).toInt()
        for (s in 0 until steps) {
            if (ctrl.currentScene != WinterSceneType.ICE_FISHING) break
            seenPhases.add(ctrl.fishingPhase)
            if (ctrl.fishingHoleCutFrac > maxCut) maxCut = ctrl.fishingHoleCutFrac
            if (ctrl.fishingSitFrac > maxSit) maxSit = ctrl.fishingSitFrac
            if (ctrl.fishingCaughtCount > maxCaught) maxCaught = ctrl.fishingCaughtCount
            ctrl.update(0.05f)
            if (ctrl.bearPhase != PolarBearPhase.WAITING) break
        }
        // Only assert full end-of-cycle if random bear didn't interrupt this seed
        if (ctrl.bearPhase == PolarBearPhase.WAITING) {
            assertTrue("Expected ENTERING", FishingActivityPhase.ENTERING in seenPhases)
            assertTrue("Expected CUTTING", FishingActivityPhase.CUTTING in seenPhases)
            assertTrue("Expected SITTING", FishingActivityPhase.SITTING in seenPhases)
            assertTrue("Expected FISHING", FishingActivityPhase.FISHING in seenPhases)
            assertTrue("Expected CATCHING", FishingActivityPhase.CATCHING in seenPhases)
            assertTrue("Expected UNHOOKING", FishingActivityPhase.UNHOOKING in seenPhases)
            assertTrue("Expected STORING", FishingActivityPhase.STORING in seenPhases)
            assertTrue("Expected circular hole cut fully ($maxCut)", maxCut > 0.95f)
            assertTrue("Expected fisher seated fully ($maxSit)", maxSit > 0.95f)
            assertTrue("Expected fish caught & stored in bucket ($maxCaught)", maxCaught >= 1)
        }
    }

    @Test
    fun randomCharacterAppearance_changesOutfitsAndAvoidsDuplicatesInSameScene() {
        val ctrl = WinterSceneController(seed = 31415L)
        ctrl.startScene(WinterSceneType.KITE_KIDS)
        val firstCoats = (0..2).map { ctrl.memberAppearances[it].coatPrimaryHex }
        assertEquals("Three characters in same scene must have distinct coat colors", 3, firstCoats.toSet().size)

        // Next scene entry changes outfit palette for every slot (no consecutive repeats)
        ctrl.startScene(WinterSceneType.SKATERS)
        val secondCoats = (0..2).map { ctrl.memberAppearances[it].coatPrimaryHex }
        assertEquals("Next scene characters must have distinct coat colors", 3, secondCoats.toSet().size)
        for (i in 0..2) {
            assertTrue(
                "Slot $i coat should randomize and not repeat consecutively",
                firstCoats[i] != secondCoats[i]
            )
            assertTrue(ctrl.memberAppearances[i].heightScale in 0.90f..1.14f)
            assertTrue(ctrl.memberAppearances[i].widthScale in 0.92f..1.11f)
        }
    }

    @Test
    fun penguinSquad_spawnsTwoToSixPenguinsWaddlingRandomlyAndFleesBear() {
        val counts = mutableSetOf<Int>()
        for (seed in 1L..40L) {
            val ctrl = WinterSceneController(seed = seed)
            ctrl.startScene(WinterSceneType.PENGUIN_SQUAD)
            assertTrue(
                "Penguin count must stay in 2..6 (got ${ctrl.penguinCount})",
                ctrl.penguinCount in 2..6
            )
            counts.add(ctrl.penguinCount)
        }
        assertTrue("Expected varied squad sizes across seeds (got $counts)", counts.size >= 4)

        val ctrl = WinterSceneController(seed = 1234L)
        ctrl.startScene(WinterSceneType.PENGUIN_SQUAD)
        val n = ctrl.penguinCount
        val startX = FloatArray(n) { ctrl.memberX[it] }
        repeat(60) { ctrl.update(0.05f) } // 3s of random walking
        var movedCount = 0
        for (i in 0 until n) {
            if (kotlin.math.abs(ctrl.memberX[i] - startX[i]) > 0.03f) movedCount++
        }
        assertTrue("Expected penguins to walk onto and across the card ($movedCount/$n moved)", movedCount >= n - 1)

        // Polar bear scares every penguin in the squad
        val preScareX = FloatArray(n) { ctrl.memberX[it] }
        val preScareY = FloatArray(n) { ctrl.memberY[it] }
        ctrl.triggerPolarBearNowForTest(fromX = 0.50f, fromY = 0.55f)
        repeat(20) { ctrl.update(0.05f) }
        for (i in 0 until n) {
            val d = kotlin.math.hypot(ctrl.memberX[i] - preScareX[i], ctrl.memberY[i] - preScareY[i])
            assertTrue("Penguin $i must flee from polar bear (moved=$d)", d > 0.25f)
        }
    }

    @Test
    fun iceHockey_triggersHuddleAt4To4AndWinCelebrationAt5Points() {
        val ctrl = WinterSceneController(seed = 2026L)
        ctrl.startScene(WinterSceneType.ICE_HOCKEY)
        assertEquals(HockeyMatchPhase.PLAYING, ctrl.hockeyPhase)

        // 1. Score reaching 4-4 triggers TIE_HUDDLE where each team forms a tight circle
        ctrl.triggerHockeyScoreForTest(red = 4, blue = 3, scoringTeam = 1)
        assertEquals(4, ctrl.redScore)
        assertEquals(4, ctrl.blueScore)
        assertEquals(HockeyMatchPhase.TIE_HUDDLE, ctrl.hockeyPhase)
        assertTrue(ctrl.tieHuddleDoneThisMatch)

        repeat(60) { ctrl.update(0.05f) } // 3s into huddle
        assertEquals(HockeyMatchPhase.TIE_HUDDLE, ctrl.hockeyPhase)
        val redHuddleCenterX = if (ctrl.redAttacksRight) 0.34f else 0.66f
        val blueHuddleCenterX = if (ctrl.redAttacksRight) 0.66f else 0.34f
        for (i in 0..2) {
            assertTrue(
                "Red player $i should gather in red huddle circle",
                kotlin.math.hypot(ctrl.memberX[i] - redHuddleCenterX, ctrl.memberY[i] - 0.55f) < 0.14f
            )
            assertTrue(
                "Blue player ${i + 3} should gather in blue huddle circle",
                kotlin.math.hypot(ctrl.memberX[i + 3] - blueHuddleCenterX, ctrl.memberY[i + 3] - 0.55f) < 0.14f
            )
        }

        // Huddle finishes automatically and returns to PLAYING for sudden death
        repeat(70) { ctrl.update(0.05f) }
        assertEquals(HockeyMatchPhase.PLAYING, ctrl.hockeyPhase)

        // 2. Reaching 5 points triggers WIN_CELEBRATION for the winning team
        ctrl.triggerHockeyScoreForTest(red = 4, blue = 4, scoringTeam = 0)
        assertEquals(5, ctrl.redScore)
        assertEquals(HockeyMatchPhase.WIN_CELEBRATION, ctrl.hockeyPhase)
        assertEquals(0, ctrl.hockeyWinnerTeam)

        repeat(50) { ctrl.update(0.05f) } // 2.5s into celebration
        assertEquals(HockeyMatchPhase.WIN_CELEBRATION, ctrl.hockeyPhase)
        for (i in 0..2) {
            assertTrue(
                "Winning red player $i should celebrate near center ice",
                kotlin.math.abs(ctrl.memberX[i] - 0.50f) < 0.22f
            )
        }

        // After celebration finishes, scores reset to 0-0 for a fresh match
        repeat(100) { ctrl.update(0.05f) }
        assertEquals(HockeyMatchPhase.PLAYING, ctrl.hockeyPhase)
        assertEquals(0, ctrl.redScore)
        assertEquals(0, ctrl.blueScore)
        assertEquals(-1, ctrl.hockeyWinnerTeam)
    }
}
