package com.example.effects

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal enum class WinterSceneType(val defaultDurationSec: Float) {
    SKATERS(12.5f),
    KITE_KIDS(48.0f),       // Randomized 42..58s per cycle (40-60 seconds)
    IGLOO_BUILDERS(14.0f),
    ICE_FISHING(84.0f),     // Randomized 68..112s per cycle (1-2 minutes)
    PENGUIN_SQUAD(18.0f),   // 2..6 waddling penguins wandering randomly
    ICE_HOCKEY(120.0f)      // Full 2 minutes continuous match
}

internal enum class HockeyMatchPhase {
    PLAYING,
    GOAL_RESET,
    TIE_HUDDLE,      // Both teams reached 4-4: discuss in a group circle
    WIN_CELEBRATION  // One team reached 5: celebrate winning
}

internal enum class PolarBearPhase {
    WAITING,
    ENTERING,
    ROARING,
    LEAVING
}

internal enum class KiteActivityPhase {
    ENTERING,
    RELEASING,
    FLYING,
    RETRIEVING,
    EXITING
}

internal enum class FishingActivityPhase {
    ENTERING,
    CUTTING,
    SITTING,
    FISHING,
    CATCHING,
    UNHOOKING,
    STORING,
    PACKING,
    STANDING,
    EXITING
}

internal enum class CoatStyle {
    PARKA,
    PUFFER,
    WOOL_COAT,
    VEST_LAYER
}

internal enum class HatStyle {
    POM_BEANIE,
    EARMUFFS,
    STRIPED_KNIT,
    FUR_HOOD
}

internal data class WinterCharacterAppearance(
    val coatPrimaryHex: Long,
    val coatShadeHex: Long,
    val pantsHex: Long,
    val hatHex: Long,
    val scarfHex: Long,
    val skinHex: Long,
    val mittenHex: Long,
    val kitePrimaryHex: Long,
    val kiteSecondaryHex: Long,
    val coatStyle: CoatStyle,
    val hatStyle: HatStyle,
    val heightScale: Float,
    val widthScale: Float,
    val phaseOffset: Float
)

/**
 * Pure Kotlin, zero-allocation-per-tick simulation for the Home card winter frozen-glass scenes.
 * Every scene randomizes character appearances, anchor positions, entry/exit edges, wind gusts,
 * activity durations (Kite Flying 40-60s, Ice Fishing 1-2 min), and polar bear visits so playback
 * always feels live and organic.
 */
internal class WinterSceneController(
    seed: Long = System.nanoTime()
) {
    private val rng = Random(seed)

    // Shuffled bag so scenes play in a fresh random order without immediate repeats
    private val sceneBag = mutableListOf<WinterSceneType>()

    var currentScene: WinterSceneType = WinterSceneType.SKATERS
        private set
    var currentSceneDurationSec: Float = WinterSceneType.SKATERS.defaultDurationSec
        private set
    var sceneElapsedSec: Float = 0f
        private set
    var totalElapsedSec: Float = 0f
        private set

    // Random appearance pool (avoids consecutive duplicate outfits across scene entries)
    private val lastCoatIndices = IntArray(6) { -1 }
    val memberAppearances: Array<WinterCharacterAppearance> = Array(6) { i ->
        buildRandomAppearance(slot = i, usedCoats = mutableSetOf())
    }

    // Randomized per-scene parameters (normalized 0..1 coordinates)
    var iglooX: Float = 0.50f
        private set
    var iglooY: Float = 0.76f
        private set

    // ---- Kite Flying state (3 characters, 40-60s sequence) ----
    var kitePhase: KiteActivityPhase = KiteActivityPhase.ENTERING
        private set
    var kiteEnterFromRight: Boolean = true
        private set
    var kiteExitToRight: Boolean = false
        private set
    var kiteBaseY: Float = 0.67f
        private set
    var kiteLiftFrac: Float = 0f // 0 = held in hand, 1 = soaring high in sky
        private set
    var kiteArmRaiseFrac: Float = 0f // 0 = normal skating arms, 1 = raised flying kite
        private set
    var kiteWindX: Float = 0.14f
        private set
    var kiteWindY: Float = -0.02f
        private set
    val kiteSpotX = FloatArray(3)
    val kiteSpotY = FloatArray(3)
    val kiteReleasePhase = FloatArray(3) // per-kid hand release & wind sway offset

    // ---- Ice Fishing state (60-120s sequence with auger, rod & bucket) ----
    var fishingPhase: FishingActivityPhase = FishingActivityPhase.ENTERING
        private set
    var fishingHoleX: Float = 0.62f
        private set
    var fishingHoleY: Float = 0.70f
        private set
    var fishingSideSign: Float = 1f // +1 fisher stands left of hole; -1 fisher stands right
        private set
    var fishingEnterFromLeft: Boolean = true
        private set
    var fishingExitToRight: Boolean = true
        private set
    var fishingHoleCutFrac: Float = 0f // 0 = uncut ice, 1 = clean circular hole
        private set
    var fishingSitFrac: Float = 0f // 0 = standing, 1 = seated smoothly on crate
        private set
    var fishingCaughtCount: Int = 0
        private set
    var fishingCatchProgress: Float = 0f // 0..1 inside active catch/unhook/store stage
        private set
    var fishingAugerPlaced: Boolean = false
        private set
    var fishingBucketPlaced: Boolean = false
        private set
    var fishingBucketSplashTimer: Float = 0f
        private set
    private var fishingCycleTimer: Float = 0f
    private var fishingNextCatchWait: Float = 7.5f

    // ---- Free Skaters state ----
    var skaterStartFromRight = BooleanArray(3)
    var skaterAmp = FloatArray(3)
    var skaterFreq = FloatArray(3)
    var skaterBaseY = FloatArray(3)
    var skaterPhase = FloatArray(3)

    // ---- Penguin Squad state (2..6 randomly walking penguins) ----
    var penguinCount: Int = 4
        private set
    val penguinTargetX = FloatArray(6)
    val penguinTargetY = FloatArray(6)
    val penguinPauseTimer = FloatArray(6)
    val penguinScale = FloatArray(6) { 1f }
    val penguinHasScarf = BooleanArray(6)
    val penguinScarfHex = LongArray(6)
    val penguinWaddlePhase = FloatArray(6)
    val penguinSpeed = FloatArray(6) { 0.075f }
    private var penguinExitToRight: Boolean = true

    // Shared member kinematics (up to 6 members: 3 for short scenes, 6 for 3v3 hockey)
    val maxMembers = 6
    val memberX = FloatArray(maxMembers)
    val memberY = FloatArray(maxMembers)
    val memberVx = FloatArray(maxMembers)
    val memberVy = FloatArray(maxMembers)
    val memberFacingLeft = BooleanArray(maxMembers)
    val memberStopping = FloatArray(maxMembers) // 0 = gliding, 1 = braking/hockey-stop pose
    val memberPanicTimer = FloatArray(maxMembers)
    val memberEscapeAngle = FloatArray(maxMembers)

    // Circular trail buffers for smooth 2-line parallel skate tracks (6 members × 22 samples)
    val trailCapacity = 22
    val trailX = FloatArray(maxMembers * trailCapacity)
    val trailY = FloatArray(maxMembers * trailCapacity)
    val trailHead = IntArray(maxMembers)
    val trailCount = IntArray(maxMembers)
    private var trailSampleAccum = 0f

    // 3v3 Ice Hockey state (indices 0..2 = Team Red, 3..5 = Team Blue)
    var puckX: Float = 0.50f
        private set
    var puckY: Float = 0.56f
        private set
    var puckVx: Float = 0.14f
        private set
    var puckVy: Float = 0.05f
        private set
    var redScore: Int = 0
        private set
    var blueScore: Int = 0
        private set
    var goalFlashTimer: Float = 0f
        private set
    var lastGoalTeam: Int = -1 // 0 = Red, 1 = Blue
        private set
    var redAttacksRight: Boolean = true
        private set
    var hockeyPhase: HockeyMatchPhase = HockeyMatchPhase.PLAYING
        private set
    var hockeyWinnerTeam: Int = -1 // 0 = Red, 1 = Blue, -1 = none
        private set
    var hockeyPhaseTimer: Float = 0f
        private set
    var hockeyPhaseDuration: Float = 0f
        private set
    var tieHuddleDoneThisMatch: Boolean = false
        private set
    private var kickoffResetTimer = 0f
    private var hockeyStuckTimer = 0f
    private var hockeyAIUpdateAccum = 0f
    private val playerRoleOffsetX = FloatArray(6)
    private val playerRoleOffsetY = FloatArray(6)
    private val playerSpeedFactor = FloatArray(6) { 1f }
    private val playerTouchCooldown = FloatArray(6)
    private val playerDecisionTimer = FloatArray(6)
    private val playerIntent = IntArray(6)
    private val skaterStridePhase = FloatArray(3)

    // Polar bear state (can interrupt ANY scene at random time from random edge)
    var bearPhase: PolarBearPhase = PolarBearPhase.WAITING
        private set
    var bearX: Float = -0.18f
        private set
    var bearY: Float = 0.60f
        private set
    var bearTargetX: Float = 0.50f
        private set
    var bearTargetY: Float = 0.62f
        private set
    var bearExitX: Float = 1.18f
        private set
    var bearExitY: Float = 0.58f
        private set
    var bearFacingLeft: Boolean = false
        private set
    var bearRoarProgress: Float = 0f
        private set
    private var bearWaitTimer: Float = 0f
    private var bearPhaseTimer: Float = 0f
    private var bearVisitCountThisScene: Int = 0
    private var bearVisitedLastScene: Boolean = false

    // Scare broadcast flags
    var scareActive: Boolean = false
        private set
    var scarePulseRadius: Float = 0f
        private set
    private var scareCooldownAfterBear = 0f
    private var sceneEndAfterBear = false

    // Igloo / Fishing / Kite scatter flags
    val shortSceneScared = BooleanArray(3)
    val shortSceneEscapeX = FloatArray(3)
    val shortSceneEscapeY = FloatArray(3)
    val shortSceneOrigX = FloatArray(3)
    val shortSceneOrigY = FloatArray(3)
    var fisherScared: Boolean = false
        private set
    var fisherEscapeX: Float = 0f
        private set
    var fisherEscapeY: Float = 0f
        private set

    init {
        startScene(drawNextScene())
    }

    private fun buildRandomAppearance(slot: Int, usedCoats: MutableSet<Int>): WinterCharacterAppearance {
        val prevCoat = lastCoatIndices[slot]
        val available = COAT_PALETTES.indices.filter { it != prevCoat && it !in usedCoats }
        val coatIdx = if (available.isNotEmpty()) {
            available[rng.nextInt(available.size)]
        } else {
            rng.nextInt(COAT_PALETTES.size)
        }
        usedCoats.add(coatIdx)
        lastCoatIndices[slot] = coatIdx

        val coat = COAT_PALETTES[coatIdx]
        val pantsHex = PANTS_PALETTES[rng.nextInt(PANTS_PALETTES.size)]
        val hatHex = HAT_PALETTES[rng.nextInt(HAT_PALETTES.size)]
        val scarfHex = SCARF_PALETTES[rng.nextInt(SCARF_PALETTES.size)]
        val skinHex = SKIN_PALETTES[rng.nextInt(SKIN_PALETTES.size)]
        val mittenHex = if (rng.nextBoolean()) scarfHex else hatHex
        val kite = KITE_PALETTES[(coatIdx + slot * 2 + rng.nextInt(KITE_PALETTES.size)) % KITE_PALETTES.size]
        val coatStyle = CoatStyle.entries[rng.nextInt(CoatStyle.entries.size)]
        val hatStyle = HatStyle.entries[rng.nextInt(HatStyle.entries.size)]

        return WinterCharacterAppearance(
            coatPrimaryHex = coat.first,
            coatShadeHex = coat.second,
            pantsHex = pantsHex,
            hatHex = hatHex,
            scarfHex = scarfHex,
            skinHex = skinHex,
            mittenHex = mittenHex,
            kitePrimaryHex = kite.first,
            kiteSecondaryHex = kite.second,
            coatStyle = coatStyle,
            hatStyle = hatStyle,
            heightScale = randRange(0.90f, 1.13f),
            widthScale = randRange(0.92f, 1.10f),
            phaseOffset = randRange(0f, PI.toFloat() * 2f)
        )
    }

    private fun randomizeSceneAppearances() {
        val used = mutableSetOf<Int>()
        for (i in 0 until maxMembers) {
            memberAppearances[i] = buildRandomAppearance(slot = i, usedCoats = used)
        }
    }

    private fun refillSceneBag() {
        val all = WinterSceneType.entries.toMutableList()
        all.shuffle(rng)
        if (all.firstOrNull() == currentScene && all.size > 1) {
            val swap = all[0]
            all[0] = all[1]
            all[1] = swap
        }
        sceneBag.addAll(all)
    }

    private fun drawNextScene(): WinterSceneType {
        if (sceneBag.isEmpty()) refillSceneBag()
        return sceneBag.removeAt(0)
    }

    fun startScene(scene: WinterSceneType) {
        currentScene = scene
        sceneElapsedSec = 0f
        scareActive = false
        scarePulseRadius = 0f
        sceneEndAfterBear = false
        bearPhase = PolarBearPhase.WAITING
        bearVisitCountThisScene = 0
        bearRoarProgress = 0f
        scareCooldownAfterBear = 0f
        clearTrails()
        randomizeSceneAppearances()

        for (i in 0 until maxMembers) {
            memberPanicTimer[i] = 0f
            memberStopping[i] = 0f
        }
        for (i in 0..2) {
            shortSceneScared[i] = false
        }
        fisherScared = false

        when (scene) {
            WinterSceneType.SKATERS -> {
                currentSceneDurationSec = scene.defaultDurationSec
                for (i in 0..2) {
                    skaterStartFromRight[i] = rng.nextBoolean()
                    skaterBaseY[i] = (0.34f + i * 0.21f + randRange(-0.04f, 0.04f)).coerceIn(0.28f, 0.80f)
                    skaterAmp[i] = randRange(0.09f, 0.20f)
                    skaterFreq[i] = randRange(1.0f, 2.0f)
                    skaterPhase[i] = randRange(0f, PI.toFloat() * 2f)
                    val sx = if (skaterStartFromRight[i]) 1.12f else -0.12f
                    memberX[i] = sx
                    memberY[i] = skaterBaseY[i]
                    memberVx[i] = if (skaterStartFromRight[i]) -0.14f else 0.14f
                    memberVy[i] = 0f
                    memberFacingLeft[i] = skaterStartFromRight[i]
                }
            }
            WinterSceneType.KITE_KIDS -> {
                // Realistic 42..58 second kite flying activity
                currentSceneDurationSec = randRange(42.0f, 58.0f)
                kitePhase = KiteActivityPhase.ENTERING
                kiteEnterFromRight = rng.nextBoolean()
                kiteExitToRight = rng.nextBoolean()
                kiteBaseY = randRange(0.60f, 0.78f)
                kiteLiftFrac = 0f
                kiteArmRaiseFrac = 0f
                kiteWindX = if (rng.nextBoolean()) randRange(0.11f, 0.20f) else randRange(-0.20f, -0.11f)
                kiteWindY = randRange(-0.03f, 0.015f)

                // Well-separated kite spots across the card so the 3 kids never collide
                val xCenters = floatArrayOf(0.24f, 0.50f, 0.76f)
                for (i in 0..2) {
                    kiteSpotX[i] = (xCenters[i] + randRange(-0.04f, 0.04f)).coerceIn(0.17f, 0.83f)
                    kiteSpotY[i] = (kiteBaseY + (if (i == 1) -0.06f else 0.04f) + randRange(-0.03f, 0.03f))
                        .coerceIn(0.54f, 0.84f)
                    kiteReleasePhase[i] = randRange(0f, PI.toFloat() * 2f)
                    val startX = if (kiteEnterFromRight) 1.14f + i * 0.12f else -0.14f - i * 0.12f
                    memberX[i] = startX
                    memberY[i] = (kiteSpotY[i] + randRange(-0.03f, 0.03f)).coerceIn(0.50f, 0.85f)
                    memberVx[i] = if (kiteEnterFromRight) -0.18f else 0.18f
                    memberVy[i] = 0f
                    memberFacingLeft[i] = kiteEnterFromRight
                }
            }
            WinterSceneType.IGLOO_BUILDERS -> {
                currentSceneDurationSec = scene.defaultDurationSec
                iglooX = randRange(0.32f, 0.68f)
                iglooY = randRange(0.68f, 0.84f)
                val startSides = floatArrayOf(-1f, 1f, -1f)
                for (i in 0..2) {
                    memberX[i] = (iglooX + startSides[i] * (0.24f + i * 0.05f)).coerceIn(0.08f, 0.92f)
                    memberY[i] = iglooY
                    memberVx[i] = -startSides[i] * 0.08f
                    memberVy[i] = 0f
                    memberFacingLeft[i] = startSides[i] > 0f
                }
            }
            WinterSceneType.ICE_FISHING -> {
                // Realistic 68..112 second (1-2 minute) ice fishing sequence
                currentSceneDurationSec = randRange(68.0f, 112.0f)
                fishingPhase = FishingActivityPhase.ENTERING
                fishingHoleX = randRange(0.36f, 0.68f)
                fishingHoleY = randRange(0.64f, 0.80f)
                fishingSideSign = if (fishingHoleX > 0.50f) 1f else -1f
                fishingEnterFromLeft = fishingSideSign > 0f
                fishingExitToRight = rng.nextBoolean()
                fishingHoleCutFrac = 0f
                fishingSitFrac = 0f
                fishingCaughtCount = 0
                fishingCatchProgress = 0f
                fishingAugerPlaced = false
                fishingBucketPlaced = false
                fishingBucketSplashTimer = 0f
                fishingCycleTimer = 0f
                fishingNextCatchWait = randRange(6.5f, 9.5f)
                memberX[0] = if (fishingEnterFromLeft) -0.14f else 1.14f
                memberY[0] = fishingHoleY
                memberVx[0] = if (fishingEnterFromLeft) 0.16f else -0.16f
                memberVy[0] = 0f
                memberFacingLeft[0] = !fishingEnterFromLeft
            }
            WinterSceneType.PENGUIN_SQUAD -> {
                currentSceneDurationSec = randRange(15.5f, 22.0f)
                penguinCount = rng.nextInt(2, 7) // 2..6 penguins inclusive
                val enterFromRight = rng.nextBoolean()
                penguinExitToRight = rng.nextBoolean()
                val baseY = randRange(0.46f, 0.72f)
                for (i in 0 until penguinCount) {
                    val startX = if (enterFromRight) 1.08f + i * 0.09f else -0.08f - i * 0.09f
                    val startY = (baseY + randRange(-0.14f, 0.14f)).coerceIn(0.32f, 0.84f)
                    memberX[i] = startX
                    memberY[i] = startY
                    memberVx[i] = if (enterFromRight) -0.08f else 0.08f
                    memberVy[i] = 0f
                    memberFacingLeft[i] = enterFromRight
                    penguinTargetX[i] = randRange(0.18f, 0.82f)
                    penguinTargetY[i] = randRange(0.36f, 0.82f)
                    penguinPauseTimer[i] = 0f
                    penguinScale[i] = randRange(0.84f, 1.15f)
                    penguinHasScarf[i] = rng.nextFloat() < 0.65f
                    penguinScarfHex[i] = SCARF_PALETTES[rng.nextInt(SCARF_PALETTES.size)]
                    penguinWaddlePhase[i] = randRange(0f, PI.toFloat() * 2f)
                    penguinSpeed[i] = randRange(0.058f, 0.096f)
                }
            }
            WinterSceneType.ICE_HOCKEY -> {
                currentSceneDurationSec = scene.defaultDurationSec
                redScore = 0
                blueScore = 0
                lastGoalTeam = -1
                goalFlashTimer = 0f
                kickoffResetTimer = 0f
                hockeyStuckTimer = 0f
                hockeyPhase = HockeyMatchPhase.PLAYING
                hockeyWinnerTeam = -1
                hockeyPhaseTimer = 0f
                hockeyPhaseDuration = 0f
                tieHuddleDoneThisMatch = false
                redAttacksRight = rng.nextBoolean()
                for (i in 0..5) {
                    playerSpeedFactor[i] = randRange(0.84f, 1.22f)
                    playerTouchCooldown[i] = 0f
                    playerDecisionTimer[i] = randRange(0.35f, 1.8f)
                    playerIntent[i] = rng.nextInt(5)
                }
                resetHockeyPositions(randomizeSides = true)
            }
        }
        bearWaitTimer = scheduleNextPolarBear(scene, afterVisit = false)
    }

    private fun scheduleNextPolarBear(scene: WinterSceneType, afterVisit: Boolean): Float {
        if (scene == WinterSceneType.ICE_HOCKEY) {
            if (!afterVisit) {
                return if (!bearVisitedLastScene && rng.nextFloat() < 0.55f) {
                    randRange(38.0f, 68.0f)
                } else if (rng.nextFloat() < 0.35f) {
                    randRange(46.0f, 78.0f)
                } else {
                    Float.MAX_VALUE
                }
            }
            return if (bearVisitCountThisScene < 2 && rng.nextFloat() < 0.25f) {
                randRange(42.0f, 62.0f)
            } else {
                Float.MAX_VALUE
            }
        }

        if (afterVisit || bearVisitedLastScene || rng.nextFloat() >= 0.28f) {
            return Float.MAX_VALUE
        }
        return when (scene) {
            WinterSceneType.SKATERS -> randRange(3.8f, 7.6f)
            WinterSceneType.KITE_KIDS -> randRange(18.0f, 34.0f)
            WinterSceneType.IGLOO_BUILDERS -> randRange(5.2f, 9.2f)
            WinterSceneType.ICE_FISHING -> randRange(28.0f, 56.0f)
            WinterSceneType.PENGUIN_SQUAD -> randRange(6.5f, 12.0f)
            WinterSceneType.ICE_HOCKEY -> Float.MAX_VALUE
        }
    }

    private fun clearTrails() {
        for (i in 0 until maxMembers) {
            trailHead[i] = 0
            trailCount[i] = 0
        }
    }

    private fun pushTrailSample(memberIdx: Int, x: Float, y: Float) {
        val base = memberIdx * trailCapacity
        val idx = trailHead[memberIdx]
        trailX[base + idx] = x
        trailY[base + idx] = y
        trailHead[memberIdx] = (idx + 1) % trailCapacity
        if (trailCount[memberIdx] < trailCapacity) {
            trailCount[memberIdx]++
        }
    }

    private fun resetHockeyPositions(randomizeSides: Boolean) {
        puckX = randRange(0.46f, 0.54f)
        puckY = randRange(0.42f, 0.68f)
        val shotAngle = randRange(-1.15f, 1.15f) + (if (rng.nextBoolean()) 0f else PI.toFloat())
        val speed = randRange(0.14f, 0.28f)
        puckVx = cos(shotAngle) * speed
        puckVy = sin(shotAngle) * speed * randRange(0.55f, 0.95f)

        val formation = rng.nextInt(4)
        val j = if (randomizeSides) 0.065f else 0.035f
        val leftSide: Array<Pair<Float, Float>>
        val rightSide: Array<Pair<Float, Float>>
        when (formation) {
            1 -> {
                leftSide = arrayOf(0.20f to 0.56f, 0.42f to 0.38f, 0.40f to 0.72f)
                rightSide = arrayOf(0.80f to 0.56f, 0.58f to 0.36f, 0.60f to 0.74f)
            }
            2 -> {
                leftSide = arrayOf(0.16f to 0.55f, 0.32f to 0.30f, 0.33f to 0.80f)
                rightSide = arrayOf(0.84f to 0.55f, 0.68f to 0.30f, 0.67f to 0.80f)
            }
            3 -> {
                leftSide = arrayOf(
                    randRange(0.15f, 0.24f) to randRange(0.46f, 0.66f),
                    randRange(0.26f, 0.44f) to randRange(0.30f, 0.54f),
                    randRange(0.26f, 0.44f) to randRange(0.56f, 0.80f)
                )
                rightSide = arrayOf(
                    randRange(0.76f, 0.85f) to randRange(0.46f, 0.66f),
                    randRange(0.56f, 0.74f) to randRange(0.30f, 0.54f),
                    randRange(0.56f, 0.74f) to randRange(0.56f, 0.80f)
                )
            }
            else -> {
                leftSide = arrayOf(0.18f to 0.58f, 0.35f to 0.42f, 0.37f to 0.72f)
                rightSide = arrayOf(0.82f to 0.58f, 0.65f to 0.42f, 0.63f to 0.72f)
            }
        }
        val redBase = if (redAttacksRight) leftSide else rightSide
        val blueBase = if (redAttacksRight) rightSide else leftSide

        for (i in 0..2) {
            val (rx, ry) = redBase[i]
            memberX[i] = (rx + randRange(-j, j)).coerceIn(0.10f, 0.90f)
            memberY[i] = (ry + randRange(-j, j)).coerceIn(0.27f, 0.83f)
            memberVx[i] = randRange(-0.04f, 0.04f)
            memberVy[i] = randRange(-0.04f, 0.04f)
            memberFacingLeft[i] = !redAttacksRight
            playerRoleOffsetX[i] = randRange(-0.14f, 0.14f)
            playerRoleOffsetY[i] = randRange(-0.18f, 0.18f)
            playerTouchCooldown[i] = 0f
            playerDecisionTimer[i] = randRange(0.25f, 1.4f)
            playerIntent[i] = rng.nextInt(5)

            val (bx, by) = blueBase[i]
            val bi = i + 3
            memberX[bi] = (bx + randRange(-j, j)).coerceIn(0.10f, 0.90f)
            memberY[bi] = (by + randRange(-j, j)).coerceIn(0.27f, 0.83f)
            memberVx[bi] = randRange(-0.04f, 0.04f)
            memberVy[bi] = randRange(-0.04f, 0.04f)
            memberFacingLeft[bi] = redAttacksRight
            playerRoleOffsetX[bi] = randRange(-0.14f, 0.14f)
            playerRoleOffsetY[bi] = randRange(-0.18f, 0.18f)
            playerTouchCooldown[bi] = 0f
            playerDecisionTimer[bi] = randRange(0.25f, 1.4f)
            playerIntent[bi] = rng.nextInt(5)
        }
    }

    /**
     * Advance simulation by [dt] seconds (clamped for frame drops).
     */
    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.06f)
        if (dt <= 0f) return
        totalElapsedSec += dt
        sceneElapsedSec += dt

        if (goalFlashTimer > 0f) {
            goalFlashTimer = (goalFlashTimer - dt).coerceAtLeast(0f)
        }
        if (scareCooldownAfterBear > 0f) {
            scareCooldownAfterBear = (scareCooldownAfterBear - dt).coerceAtLeast(0f)
        }
        if (fishingBucketSplashTimer > 0f) {
            fishingBucketSplashTimer = (fishingBucketSplashTimer - dt).coerceAtLeast(0f)
        }

        when (currentScene) {
            WinterSceneType.ICE_HOCKEY -> updateIceHockey(dt)
            WinterSceneType.SKATERS -> updateSkaters(dt)
            WinterSceneType.KITE_KIDS -> updateKiteKids(dt)
            WinterSceneType.IGLOO_BUILDERS -> updateIglooBuilders(dt)
            WinterSceneType.ICE_FISHING -> updateIceFishing(dt)
            WinterSceneType.PENGUIN_SQUAD -> updatePenguinSquad(dt)
        }

        updatePolarBear(dt)

        if (scareActive) {
            scarePulseRadius = (scarePulseRadius + dt * 0.72f).coerceAtMost(1.2f)
            updateScaredEscape(dt)
        }

        // Record smooth parallel dual-blade skate trails (or soft footprint trail for penguins)
        trailSampleAccum += dt
        if (trailSampleAccum >= 0.032f) {
            trailSampleAccum = 0f
            val activeCount = when (currentScene) {
                WinterSceneType.ICE_HOCKEY -> 6
                WinterSceneType.ICE_FISHING -> 1
                WinterSceneType.PENGUIN_SQUAD -> penguinCount
                else -> 3
            }
            for (i in 0 until activeCount) {
                val speed = hypot(memberVx[i], memberVy[i])
                if (speed > 0.015f || currentScene == WinterSceneType.ICE_HOCKEY) {
                    pushTrailSample(i, memberX[i], memberY[i])
                }
            }
        }

        val allowAutoAdvance = bearPhase == PolarBearPhase.WAITING && scareCooldownAfterBear <= 0f
        if (sceneEndAfterBear && allowAutoAdvance) {
            bearVisitedLastScene = bearVisitCountThisScene > 0
            startScene(drawNextScene())
        } else if (allowAutoAdvance && sceneElapsedSec >= currentSceneDurationSec) {
            bearVisitedLastScene = bearVisitCountThisScene > 0
            startScene(drawNextScene())
        }
    }

    private fun updateSkaters(dt: Float) {
        val dur = currentSceneDurationSec
        val rawU = (sceneElapsedSec / dur).coerceIn(0f, 1.05f)
        for (i in 0..2) {
            if (shortSceneScared[i]) continue
            val stagger = i * 0.06f
            val baseU = (rawU - stagger).coerceIn(0f, 1f)
            // Smooth acceleration/deceleration curve + push-and-glide speed surge
            skaterStridePhase[i] = baseU * (2.6f + skaterFreq[i] * 0.8f) * PI.toFloat() + skaterPhase[i]
            val glideSurge = sin(skaterStridePhase[i]) * 0.018f
            val u = (baseU + glideSurge).coerceIn(0f, 1f)
            val fromRight = skaterStartFromRight[i]
            val targetX = if (fromRight) 1.08f - u * 1.16f else -0.08f + u * 1.16f
            val carveWave = sin(u * skaterFreq[i] * PI.toFloat() * 1.15f + skaterPhase[i]) * skaterAmp[i] +
                cos(u * skaterFreq[i] * PI.toFloat() * 2.1f + skaterPhase[i]) * (skaterAmp[i] * 0.22f)
            val targetY = (skaterBaseY[i] + carveWave).coerceIn(0.24f, 0.86f)
            val desiredVx = ((targetX - memberX[i]) / dt).coerceIn(-0.42f, 0.42f)
            val desiredVy = ((targetY - memberY[i]) / dt).coerceIn(-0.42f, 0.42f)
            val blend = (dt * 6.0f).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * blend
            memberVy[i] += (desiredVy - memberVy[i]) * blend
            memberStopping[i] = 0f
            if (abs(memberVx[i]) > 0.018f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }
            memberX[i] = targetX
            memberY[i] = targetY
            shortSceneOrigX[i] = targetX
            shortSceneOrigY[i] = targetY
        }
    }

    private fun updateKiteKids(dt: Float) {
        val dur = currentSceneDurationSec
        val t = sceneElapsedSec
        val enterEnd = 4.6f
        val releaseEnd = enterEnd + 3.0f
        val exitStart = dur - 4.6f
        val retrieveStart = exitStart - 3.0f

        // Smooth organic wind gusts drifting the kites naturally
        val baseWindSign = if (kiteWindX >= 0f) 1f else -1f
        kiteWindX = baseWindSign * (0.14f + 0.06f * sin(totalElapsedSec * 0.65f) + 0.025f * cos(totalElapsedSec * 1.7f))
        kiteWindY = -0.015f + 0.022f * sin(totalElapsedSec * 0.9f + 0.8f)

        kitePhase = when {
            t < enterEnd -> KiteActivityPhase.ENTERING
            t < releaseEnd -> KiteActivityPhase.RELEASING
            t < retrieveStart -> KiteActivityPhase.FLYING
            t < exitStart -> KiteActivityPhase.RETRIEVING
            else -> KiteActivityPhase.EXITING
        }

        when (kitePhase) {
            KiteActivityPhase.ENTERING -> {
                kiteLiftFrac = 0f
                kiteArmRaiseFrac = (t / enterEnd).coerceIn(0f, 1f) * 0.35f
            }
            KiteActivityPhase.RELEASING -> {
                val p = ((t - enterEnd) / (releaseEnd - enterEnd)).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                kiteLiftFrac = eased
                kiteArmRaiseFrac = 0.35f + eased * 0.65f
            }
            KiteActivityPhase.FLYING -> {
                kiteLiftFrac = 1f
                kiteArmRaiseFrac = 1f
            }
            KiteActivityPhase.RETRIEVING -> {
                val p = ((t - retrieveStart) / (exitStart - retrieveStart)).coerceIn(0f, 1f)
                val eased = p * p
                kiteLiftFrac = 1f - eased
                kiteArmRaiseFrac = 1f - eased * 0.65f
            }
            KiteActivityPhase.EXITING -> {
                kiteLiftFrac = 0f
                kiteArmRaiseFrac = 0.25f
            }
        }

        for (i in 0..2) {
            if (shortSceneScared[i]) continue
            val tx: Float
            val ty: Float
            val targetStop: Float
            when (kitePhase) {
                KiteActivityPhase.ENTERING -> {
                    val stagger = i * 0.45f
                    val u = ((t - stagger) / (enterEnd - 0.9f)).coerceIn(0f, 1f)
                    val eased = 1f - (1f - u) * (1f - u) * (1f - u)
                    val startX = if (kiteEnterFromRight) 1.14f + i * 0.10f else -0.14f - i * 0.10f
                    tx = startX + (kiteSpotX[i] - startX) * eased
                    ty = kiteSpotY[i] + sin(u * PI.toFloat()) * (if (i == 1) -0.04f else 0.04f)
                    // Smooth hockey-stop deceleration as they arrive at their flying spots
                    targetStop = if (u in 0.76f..0.98f) (1f - abs(u - 0.87f) / 0.11f).coerceIn(0f, 1f) else 0f
                }
                KiteActivityPhase.RELEASING, KiteActivityPhase.FLYING, KiteActivityPhase.RETRIEVING -> {
                    val driftAmt = if (kitePhase == KiteActivityPhase.FLYING) 0.036f else 0.010f
                    tx = (kiteSpotX[i] + sin(totalElapsedSec * 0.62f + kiteReleasePhase[i]) * driftAmt).coerceIn(0.12f, 0.88f)
                    ty = (kiteSpotY[i] + cos(totalElapsedSec * 0.48f + kiteReleasePhase[i] * 1.3f) * driftAmt * 0.45f).coerceIn(0.50f, 0.85f)
                    targetStop = 0f
                }
                KiteActivityPhase.EXITING -> {
                    val u = ((t - exitStart) / (dur - exitStart)).coerceIn(0f, 1f)
                    val eased = u * u
                    val exitX = if (kiteExitToRight) 1.18f + i * 0.10f else -0.18f - i * 0.10f
                    tx = kiteSpotX[i] + (exitX - kiteSpotX[i]) * eased
                    ty = kiteSpotY[i] + sin(u * PI.toFloat() * 0.8f) * 0.025f
                    targetStop = 0f
                }
            }

            val desiredVx = ((tx - memberX[i]) / dt).coerceIn(-0.46f, 0.46f)
            val desiredVy = ((ty - memberY[i]) / dt).coerceIn(-0.46f, 0.46f)
            val steer = (dt * 6.5f).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * steer
            memberVy[i] += (desiredVy - memberVy[i]) * steer
            memberStopping[i] += (targetStop - memberStopping[i]) * (dt * 7.0f).coerceAtMost(1f)

            val speed = hypot(memberVx[i], memberVy[i])
            if (kitePhase == KiteActivityPhase.ENTERING || kitePhase == KiteActivityPhase.EXITING) {
                if (abs(memberVx[i]) > 0.016f) memberFacingLeft[i] = memberVx[i] < 0f
            } else {
                // While flying kites, face into/along the wind so they look toward their soaring kites
                memberFacingLeft[i] = kiteWindX < 0f && speed < 0.06f
            }

            memberX[i] = tx
            memberY[i] = ty
            shortSceneOrigX[i] = tx
            shortSceneOrigY[i] = ty
        }
    }

    private fun updateIglooBuilders(dt: Float) {
        val p = (sceneElapsedSec / currentSceneDurationSec).coerceIn(0f, 1f)
        val buildFrac = ((p - 0.04f) / 0.62f).coerceIn(0f, 1f)
        val sides = floatArrayOf(-1f, 1f, -1f)
        val dists = floatArrayOf(0.24f, 0.23f, 0.34f)
        for (i in 0..2) {
            if (shortSceneScared[i]) continue
            val celebrate = buildFrac >= 0.95f
            val carryCycle = (totalElapsedSec * 0.56f + i * 0.37f) % 1f
            val skateOffset = if (celebrate) {
                dists[i] * (0.62f + 0.14f * sin(totalElapsedSec * 2.8f + i * 2.1f))
            } else {
                val ping = if (carryCycle < 0.5f) carryCycle * 2f else (1f - carryCycle) * 2f
                0.10f + ping * (dists[i] - 0.08f)
            }
            val nx = (iglooX + sides[i] * skateOffset).coerceIn(0.08f, 0.92f)
            val ny = (iglooY + sin(totalElapsedSec * 2.4f + i * 1.5f) * (if (celebrate) 0.03f else 0.015f)).coerceIn(0.60f, 0.86f)
            val desiredVx = ((nx - memberX[i]) / dt).coerceIn(-0.42f, 0.42f)
            val desiredVy = ((ny - memberY[i]) / dt).coerceIn(-0.42f, 0.42f)
            val steer = (dt * 6.5f).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * steer
            memberVy[i] += (desiredVy - memberVy[i]) * steer
            val speed = hypot(memberVx[i], memberVy[i])
            memberStopping[i] = if (speed < 0.035f) (1f - speed / 0.035f) * 0.55f else 0f
            if (abs(memberVx[i]) > 0.018f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            } else if (abs(memberVx[i]) < 0.004f) {
                memberFacingLeft[i] = (sides[i] > 0f && carryCycle < 0.5f) || (sides[i] < 0f && carryCycle >= 0.5f)
            }
            memberX[i] = nx
            memberY[i] = ny
            shortSceneOrigX[i] = nx
            shortSceneOrigY[i] = ny
        }
    }

    private fun updateIceFishing(dt: Float) {
        if (fisherScared) return
        val dur = currentSceneDurationSec
        val t = sceneElapsedSec

        val enterEnd = 5.2f
        val cutEnd = 10.6f
        val sitEnd = 12.2f
        val packStart = dur - 9.2f
        val standStart = dur - 7.0f
        val exitStart = dur - 5.2f

        val standX = fishingHoleX - fishingSideSign * 0.145f
        val cutSpotX = fishingHoleX - fishingSideSign * 0.07f
        val startX = if (fishingEnterFromLeft) -0.14f else 1.14f
        val exitX = if (fishingExitToRight) 1.18f else -0.18f

        var nx = standX
        val ny = fishingHoleY
        var targetStop = 0f

        when {
            t < enterEnd -> {
                fishingPhase = FishingActivityPhase.ENTERING
                fishingHoleCutFrac = 0f
                fishingSitFrac = 0f
                fishingAugerPlaced = false
                fishingBucketPlaced = false
                val u = (t / enterEnd).coerceIn(0f, 1f)
                val eased = 1f - (1f - u) * (1f - u) * (1f - u)
                nx = startX + (cutSpotX - startX) * eased
                memberFacingLeft[0] = fishingSideSign < 0f
                targetStop = if (u in 0.78f..0.98f) (1f - abs(u - 0.88f) / 0.10f).coerceIn(0f, 1f) else 0f
            }
            t < cutEnd -> {
                fishingPhase = FishingActivityPhase.CUTTING
                val u = ((t - enterEnd) / (cutEnd - enterEnd)).coerceIn(0f, 1f)
                fishingHoleCutFrac = u
                fishingSitFrac = 0f
                fishingAugerPlaced = false
                fishingBucketPlaced = true // sets bucket nearby before drilling
                nx = cutSpotX
                memberFacingLeft[0] = fishingSideSign < 0f
            }
            t < sitEnd -> {
                fishingPhase = FishingActivityPhase.SITTING
                val u = ((t - cutEnd) / (sitEnd - cutEnd)).coerceIn(0f, 1f)
                val eased = u * u * (3f - 2f * u)
                fishingHoleCutFrac = 1f
                fishingSitFrac = eased
                fishingAugerPlaced = true
                fishingBucketPlaced = true
                nx = cutSpotX + (standX - cutSpotX) * eased
                memberFacingLeft[0] = fishingSideSign < 0f
            }
            t < packStart -> {
                fishingHoleCutFrac = 1f
                fishingSitFrac = 1f
                fishingAugerPlaced = true
                fishingBucketPlaced = true
                nx = standX
                memberFacingLeft[0] = fishingSideSign < 0f

                // Repeating natural fishing loop: wait -> catch -> unhook -> store in bucket -> repeat
                fishingCycleTimer += dt
                val catchEnd = fishingNextCatchWait + 2.0f
                val unhookEnd = catchEnd + 1.6f
                val storeEnd = unhookEnd + 1.8f

                when {
                    fishingCycleTimer < fishingNextCatchWait -> {
                        fishingPhase = FishingActivityPhase.FISHING
                        fishingCatchProgress = 0f
                    }
                    fishingCycleTimer < catchEnd -> {
                        fishingPhase = FishingActivityPhase.CATCHING
                        fishingCatchProgress = ((fishingCycleTimer - fishingNextCatchWait) / 2.0f).coerceIn(0f, 1f)
                    }
                    fishingCycleTimer < unhookEnd -> {
                        fishingPhase = FishingActivityPhase.UNHOOKING
                        fishingCatchProgress = ((fishingCycleTimer - catchEnd) / 1.6f).coerceIn(0f, 1f)
                    }
                    fishingCycleTimer < storeEnd -> {
                        if (fishingPhase != FishingActivityPhase.STORING) {
                            fishingPhase = FishingActivityPhase.STORING
                        }
                        fishingCatchProgress = ((fishingCycleTimer - unhookEnd) / 1.8f).coerceIn(0f, 1f)
                        if (fishingCatchProgress >= 0.78f && fishingBucketSplashTimer <= 0f) {
                            fishingCaughtCount = (fishingCaughtCount + 1).coerceAtMost(9)
                            fishingBucketSplashTimer = 0.65f
                        }
                    }
                    else -> {
                        fishingCycleTimer = 0f
                        fishingNextCatchWait = randRange(6.5f, 10.5f)
                        fishingPhase = FishingActivityPhase.FISHING
                        fishingCatchProgress = 0f
                    }
                }
            }
            t < standStart -> {
                fishingPhase = FishingActivityPhase.PACKING
                fishingHoleCutFrac = 1f
                val u = ((t - packStart) / (standStart - packStart)).coerceIn(0f, 1f)
                fishingSitFrac = 1f - u * 0.25f
                fishingAugerPlaced = u < 0.55f
                fishingBucketPlaced = u < 0.75f
                fishingCatchProgress = 0f
                nx = standX
                memberFacingLeft[0] = fishingSideSign < 0f
            }
            t < exitStart -> {
                fishingPhase = FishingActivityPhase.STANDING
                val u = ((t - standStart) / (exitStart - standStart)).coerceIn(0f, 1f)
                val eased = u * u * (3f - 2f * u)
                fishingHoleCutFrac = 1f
                fishingSitFrac = (1f - eased) * 0.75f
                fishingAugerPlaced = false
                fishingBucketPlaced = false
                nx = standX
                memberFacingLeft[0] = !fishingExitToRight
            }
            else -> {
                fishingPhase = FishingActivityPhase.EXITING
                val u = ((t - exitStart) / (dur - exitStart)).coerceIn(0f, 1f)
                val eased = u * u
                fishingHoleCutFrac = 1f
                fishingSitFrac = 0f
                fishingAugerPlaced = false
                fishingBucketPlaced = false
                nx = standX + (exitX - standX) * eased
                memberFacingLeft[0] = !fishingExitToRight
            }
        }

        val desiredVx = ((nx - memberX[0]) / dt).coerceIn(-0.45f, 0.45f)
        val steer = (dt * 7.0f).coerceAtMost(1f)
        memberVx[0] += (desiredVx - memberVx[0]) * steer
        memberVy[0] = 0f
        memberStopping[0] += (targetStop - memberStopping[0]) * (dt * 7.0f).coerceAtMost(1f)
        memberX[0] = nx
        memberY[0] = ny
        shortSceneOrigX[0] = nx
        shortSceneOrigY[0] = ny
    }

    private fun updatePenguinSquad(dt: Float) {
        val exitStart = (currentSceneDurationSec - 3.6f).coerceAtLeast(6.0f)
        val exiting = sceneElapsedSec >= exitStart

        for (i in 0 until penguinCount) {
            if (i < 3 && shortSceneScared[i]) continue
            if (scareActive) continue

            if (!exiting && penguinPauseTimer[i] > 0f) {
                penguinPauseTimer[i] = (penguinPauseTimer[i] - dt).coerceAtLeast(0f)
                memberVx[i] *= (1f - dt * 8f).coerceAtLeast(0f)
                memberVy[i] *= (1f - dt * 8f).coerceAtLeast(0f)
                penguinWaddlePhase[i] = (penguinWaddlePhase[i] + dt * 3.8f) % (2f * PI.toFloat() * 100f)
                continue
            }

            val tx: Float
            val ty: Float
            if (exiting) {
                tx = if (penguinExitToRight) 1.24f + i * 0.06f else -0.24f - i * 0.06f
                ty = memberY[i] + sin(totalElapsedSec * 1.4f + i) * 0.02f
            } else {
                tx = penguinTargetX[i]
                ty = penguinTargetY[i]
            }

            val dx = tx - memberX[i]
            val dy = ty - memberY[i]
            val dist = hypot(dx, dy).coerceAtLeast(0.0001f)

            if (!exiting && dist < 0.032f) {
                penguinPauseTimer[i] = randRange(0.45f, 1.75f)
                penguinTargetX[i] = randRange(0.14f, 0.86f)
                penguinTargetY[i] = randRange(0.32f, 0.83f)
                continue
            }

            val spd = if (exiting) penguinSpeed[i] * 1.45f else penguinSpeed[i]
            var desiredVx = (dx / dist) * spd
            var desiredVy = (dy / dist) * spd

            // Soft separation so penguins walk as a cute squad without overlapping
            for (j in 0 until penguinCount) {
                if (i == j) continue
                val sx = memberX[i] - memberX[j]
                val sy = memberY[i] - memberY[j]
                val sd = hypot(sx, sy)
                if (sd in 0.0001f..0.092f) {
                    val push = ((0.092f - sd) / 0.092f) * 0.09f
                    desiredVx += (sx / sd) * push
                    desiredVy += (sy / sd) * push
                }
            }

            val blend = (dt * 5.0f).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * blend
            memberVy[i] += (desiredVy - memberVy[i]) * blend
            memberX[i] += memberVx[i] * dt
            memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(0.26f, 0.88f)
            if (!exiting) {
                memberX[i] = memberX[i].coerceIn(0.04f, 0.96f)
            }

            if (abs(memberVx[i]) > 0.012f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }
            val moveSpeed = hypot(memberVx[i], memberVy[i])
            penguinWaddlePhase[i] = (penguinWaddlePhase[i] + dt * (5.2f + moveSpeed * 58f)) % (2f * PI.toFloat() * 100f)
        }
    }

    private fun handleHockeyGoalScored(scoringTeam: Int) {
        if (scoringTeam == 0) {
            redScore++
            lastGoalTeam = 0
        } else {
            blueScore++
            lastGoalTeam = 1
        }
        goalFlashTimer = 1.6f
        puckVx *= 0.15f
        puckVy *= 0.15f

        when {
            redScore >= 5 || blueScore >= 5 -> {
                hockeyWinnerTeam = if (redScore >= 5) 0 else 1
                hockeyPhase = HockeyMatchPhase.WIN_CELEBRATION
                hockeyPhaseTimer = 0f
                hockeyPhaseDuration = 6.5f
                goalFlashTimer = 2.6f
                kickoffResetTimer = 0f
            }
            redScore == 4 && blueScore == 4 && !tieHuddleDoneThisMatch -> {
                tieHuddleDoneThisMatch = true
                hockeyPhase = HockeyMatchPhase.TIE_HUDDLE
                hockeyPhaseTimer = 0f
                hockeyPhaseDuration = 5.5f
                kickoffResetTimer = 0f
                puckX = 0.50f
                puckY = 0.55f
                puckVx = 0f
                puckVy = 0f
            }
            else -> {
                hockeyPhase = HockeyMatchPhase.GOAL_RESET
                kickoffResetTimer = randRange(0.95f, 1.55f)
            }
        }
    }

    private fun updateIceHockey(dt: Float) {
        if (hockeyPhase == HockeyMatchPhase.TIE_HUDDLE && !scareActive) {
            hockeyPhaseTimer += dt
            puckX += (0.50f - puckX) * (dt * 4f).coerceAtMost(1f)
            puckY += (0.55f - puckY) * (dt * 4f).coerceAtMost(1f)
            puckVx = 0f
            puckVy = 0f
            val redHuddleX = if (redAttacksRight) 0.34f else 0.66f
            val blueHuddleX = if (redAttacksRight) 0.66f else 0.34f
            val huddleY = 0.55f
            val rX = 0.056f
            val rY = 0.095f
            for (i in 0..5) {
                val isRed = i < 3
                val slot = i % 3
                val cx = if (isRed) redHuddleX else blueHuddleX
                val angle = slot * (2f * PI.toFloat() / 3f) + (if (isRed) 0.35f else -0.35f)
                val tx = cx + cos(angle) * rX
                val ty = huddleY + sin(angle) * rY
                val dx = tx - memberX[i]
                val dy = ty - memberY[i]
                val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
                val desiredVx = if (dist > 0.008f) (dx / dist) * min(0.24f, dist * 3.2f) else 0f
                val desiredVy = if (dist > 0.008f) (dy / dist) * min(0.24f, dist * 3.2f) else 0f
                val blend = (dt * 6.0f).coerceAtMost(1f)
                memberVx[i] += (desiredVx - memberVx[i]) * blend
                memberVy[i] += (desiredVy - memberVy[i]) * blend
                memberX[i] = (memberX[i] + memberVx[i] * dt).coerceIn(0.08f, 0.92f)
                memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(0.25f, 0.85f)
                memberStopping[i] += ((if (dist < 0.03f) 0.25f else 0f) - memberStopping[i]) * (dt * 5f).coerceAtMost(1f)
                // Face inward toward the center of the team discussion circle
                memberFacingLeft[i] = memberX[i] > cx
            }
            if (hockeyPhaseTimer >= hockeyPhaseDuration) {
                hockeyPhase = HockeyMatchPhase.PLAYING
                hockeyPhaseTimer = 0f
                resetHockeyPositions(randomizeSides = false)
            }
            return
        }

        if (hockeyPhase == HockeyMatchPhase.WIN_CELEBRATION && !scareActive) {
            hockeyPhaseTimer += dt
            puckVx *= (1f - dt * 6f).coerceAtLeast(0f)
            puckVy *= (1f - dt * 6f).coerceAtLeast(0f)
            val winnersAreRed = hockeyWinnerTeam == 0
            for (i in 0..5) {
                val isWinner = (i < 3) == winnersAreRed
                val slot = i % 3
                val tx: Float
                val ty: Float
                if (isWinner) {
                    val spreadAngle = (slot - 1) * 0.95f
                    tx = 0.50f + sin(spreadAngle) * 0.11f
                    ty = 0.62f + (if (slot == 1) -0.05f else 0.03f)
                } else {
                    val sideX = if (winnersAreRed) (if (redAttacksRight) 0.80f else 0.20f) else (if (redAttacksRight) 0.20f else 0.80f)
                    tx = sideX + (slot - 1) * 0.045f
                    ty = 0.42f + slot * 0.14f
                }
                val dx = tx - memberX[i]
                val dy = ty - memberY[i]
                val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
                val maxSpd = if (isWinner) 0.26f else 0.14f
                val desiredVx = if (dist > 0.01f) (dx / dist) * min(maxSpd, dist * 3.0f) else 0f
                val desiredVy = if (dist > 0.01f) (dy / dist) * min(maxSpd, dist * 3.0f) else 0f
                val blend = (dt * 5.5f).coerceAtMost(1f)
                memberVx[i] += (desiredVx - memberVx[i]) * blend
                memberVy[i] += (desiredVy - memberVy[i]) * blend
                memberX[i] = (memberX[i] + memberVx[i] * dt).coerceIn(0.08f, 0.92f)
                memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(0.25f, 0.85f)
                memberStopping[i] += (0f - memberStopping[i]) * (dt * 5f).coerceAtMost(1f)
                memberFacingLeft[i] = memberX[i] > 0.50f
            }
            if (hockeyPhaseTimer >= hockeyPhaseDuration) {
                redScore = 0
                blueScore = 0
                hockeyWinnerTeam = -1
                tieHuddleDoneThisMatch = false
                lastGoalTeam = -1
                hockeyPhase = HockeyMatchPhase.PLAYING
                hockeyPhaseTimer = 0f
                redAttacksRight = !redAttacksRight
                resetHockeyPositions(randomizeSides = true)
            }
            return
        }

        if (kickoffResetTimer > 0f && !scareActive) {
            kickoffResetTimer = (kickoffResetTimer - dt).coerceAtLeast(0f)
            if (kickoffResetTimer == 0f) {
                hockeyPhase = HockeyMatchPhase.PLAYING
                resetHockeyPositions(randomizeSides = true)
            }
            return
        }

        for (i in 0..5) {
            if (playerTouchCooldown[i] > 0f) {
                playerTouchCooldown[i] = (playerTouchCooldown[i] - dt).coerceAtLeast(0f)
            }
            playerDecisionTimer[i] -= dt
            if (playerDecisionTimer[i] <= 0f) {
                playerDecisionTimer[i] = randRange(0.55f, 2.2f)
                playerIntent[i] = rng.nextInt(5)
                playerRoleOffsetX[i] = randRange(-0.16f, 0.16f)
                playerRoleOffsetY[i] = randRange(-0.22f, 0.22f)
                playerSpeedFactor[i] = randRange(0.84f, 1.24f)
            }
        }

        hockeyAIUpdateAccum += dt
        if (hockeyAIUpdateAccum >= 1.5f) {
            hockeyAIUpdateAccum = 0f
            for (i in 0..5) {
                if (rng.nextFloat() < 0.45f) {
                    playerRoleOffsetX[i] = randRange(-0.18f, 0.18f)
                    playerRoleOffsetY[i] = randRange(-0.24f, 0.24f)
                }
            }
        }

        val minX = 0.07f
        val maxX = 0.93f
        val minY = 0.24f
        val maxY = 0.86f
        val goalYTop = 0.45f
        val goalYBot = 0.67f

        puckX += puckVx * dt
        puckY += puckVy * dt
        val friction = 1f - (0.34f * dt).coerceAtMost(0.25f)
        puckVx *= friction
        puckVy *= friction

        val puckSpeed = hypot(puckVx, puckVy)
        if (!scareActive && puckSpeed < 0.035f) {
            hockeyStuckTimer += dt
            if (hockeyStuckTimer > 0.95f) {
                hockeyStuckTimer = 0f
                val a = randRange(0f, PI.toFloat() * 2f)
                val kick = randRange(0.14f, 0.26f)
                puckVx = cos(a) * kick
                puckVy = sin(a) * kick
            }
        } else {
            hockeyStuckTimer = 0f
        }

        if (puckY < minY) {
            puckY = minY
            puckVy = abs(puckVy) * randRange(0.82f, 0.98f)
            puckVx += randRange(-0.04f, 0.04f)
        } else if (puckY > maxY) {
            puckY = maxY
            puckVy = -abs(puckVy) * randRange(0.82f, 0.98f)
            puckVx += randRange(-0.04f, 0.04f)
        }

        val leftGoalDefendedByRed = redAttacksRight
        if (puckX < minX + 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                handleHockeyGoalScored(if (leftGoalDefendedByRed) 1 else 0)
                return
            } else {
                puckX = minX + 0.02f
                puckVx = abs(puckVx) * randRange(0.80f, 0.96f)
                puckVy += randRange(-0.05f, 0.05f)
            }
        } else if (puckX > maxX - 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                handleHockeyGoalScored(if (leftGoalDefendedByRed) 0 else 1)
                return
            } else {
                puckX = maxX - 0.02f
                puckVx = -abs(puckVx) * randRange(0.80f, 0.96f)
                puckVy += randRange(-0.05f, 0.05f)
            }
        }

        if (scareActive) return

        var redChaser = 1
        var redBestDist = 9f
        for (i in 1..2) {
            val d = hypot(memberX[i] - puckX, memberY[i] - puckY)
            if (d < redBestDist) {
                redBestDist = d
                redChaser = i
            }
        }
        var blueChaser = 4
        var blueBestDist = 9f
        for (i in 4..5) {
            val d = hypot(memberX[i] - puckX, memberY[i] - puckY)
            if (d < blueBestDist) {
                blueBestDist = d
                blueChaser = i
            }
        }

        for (i in 0..5) {
            val isRed = i < 3
            val attacksRight = if (isRed) redAttacksRight else !redAttacksRight
            val isGoalie = (i == 0 || i == 3)
            val isChaser = (i == redChaser || i == blueChaser)
            val attackDir = if (attacksRight) 1f else -1f

            val leadX = (puckX + puckVx * 0.28f).coerceIn(minX + 0.03f, maxX - 0.03f)
            val leadY = (puckY + puckVy * 0.28f).coerceIn(minY + 0.03f, maxY - 0.03f)

            val tx: Float
            val ty: Float
            when {
                isGoalie -> {
                    val creaseX = if (attacksRight) 0.14f else 0.86f
                    val stepOut = if ((attacksRight && puckX < 0.35f) || (!attacksRight && puckX > 0.65f)) 0.035f * attackDir else 0f
                    tx = (creaseX + stepOut + playerRoleOffsetX[i] * 0.15f).coerceIn(minX + 0.05f, maxX - 0.05f)
                    ty = (leadY + sin(totalElapsedSec * 3.1f + i) * 0.015f).coerceIn(goalYTop - 0.05f, goalYBot + 0.05f)
                }
                isChaser -> {
                    val weave = sin(totalElapsedSec * 3.8f + i * 2.3f) * 0.035f
                    tx = leadX
                    ty = (leadY + weave).coerceIn(minY + 0.04f, maxY - 0.04f)
                }
                else -> {
                    when (playerIntent[i]) {
                        1 -> {
                            tx = (puckX + attackDir * 0.20f + playerRoleOffsetX[i] * 0.5f).coerceIn(minX + 0.08f, maxX - 0.08f)
                            ty = (if (puckY > 0.55f) 0.34f else 0.74f) + playerRoleOffsetY[i] * 0.25f
                        }
                        2 -> {
                            tx = (if (attacksRight) 0.74f else 0.26f) + playerRoleOffsetX[i] * 0.35f
                            ty = (0.56f + playerRoleOffsetY[i] * 0.55f).coerceIn(goalYTop - 0.04f, goalYBot + 0.04f)
                        }
                        3 -> {
                            tx = (if (attacksRight) 0.34f else 0.66f) + playerRoleOffsetX[i] * 0.45f
                            ty = (0.56f + (puckY - 0.56f) * 0.6f).coerceIn(minY + 0.08f, maxY - 0.08f)
                        }
                        else -> {
                            tx = (puckX + attackDir * 0.14f + playerRoleOffsetX[i]).coerceIn(minX + 0.08f, maxX - 0.08f)
                            ty = (puckY + playerRoleOffsetY[i] * 1.4f).coerceIn(minY + 0.06f, maxY - 0.06f)
                        }
                    }
                }
            }

            val dx = tx - memberX[i]
            val dy = ty - memberY[i]
            val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
            val baseSpeed = when {
                isGoalie -> 0.17f
                isChaser -> 0.26f
                else -> 0.21f
            }
            val maxSpeed = baseSpeed * playerSpeedFactor[i]
            val desiredVx = (dx / dist) * min(maxSpeed, dist * 2.4f)
            val desiredVy = (dy / dist) * min(maxSpeed, dist * 2.4f)
            val prevSpeed = hypot(memberVx[i], memberVy[i])
            // Lower steering snap creates smooth ice-carving drift & acceleration/deceleration
            val steer = (2.8f * dt).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * steer
            memberVy[i] += (desiredVy - memberVy[i]) * steer

            // Hockey-stop detection when reversing direction hard at speed
            val hardTurn = (desiredVx * memberVx[i] < -0.008f) && prevSpeed > 0.10f
            val targetStop = if (hardTurn) 0.85f else 0f
            memberStopping[i] += (targetStop - memberStopping[i]) * (dt * 7.5f).coerceAtMost(1f)

            // Soft separation so teammates/opponents never stack on top of each other
            for (j in 0..5) {
                if (i == j) continue
                val sx = memberX[i] - memberX[j]
                val sy = memberY[i] - memberY[j]
                val sd = hypot(sx, sy)
                if (sd in 0.0001f..0.098f) {
                    val push = ((0.098f - sd) / 0.098f) * 0.25f * dt
                    memberVx[i] += (sx / sd) * push
                    memberVy[i] += (sy / sd) * push
                }
            }

            memberX[i] = (memberX[i] + memberVx[i] * dt).coerceIn(minX, maxX)
            memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(minY, maxY)
            if (abs(memberVx[i]) > 0.032f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }

            val pd = hypot(memberX[i] - puckX, memberY[i] - puckY)
            if (pd < 0.058f && playerTouchCooldown[i] <= 0f) {
                playerTouchCooldown[i] = randRange(0.24f, 0.45f)
                if (isGoalie) {
                    val reboundY = randRange(0.22f, 0.88f)
                    val rx = (if (attacksRight) 0.58f else 0.42f) - puckX
                    val ry = reboundY - puckY
                    val rd = hypot(rx, ry).coerceAtLeast(0.001f)
                    val clearSpeed = randRange(0.24f, 0.39f)
                    puckVx = (rx / rd) * clearSpeed
                    puckVy = (ry / rd) * clearSpeed
                } else {
                    val actionRoll = rng.nextFloat()
                    val teammateIdx = if (isRed) (if (i == 1) 2 else 1) else (if (i == 4) 5 else 4)
                    val distToOppGoal = abs((if (attacksRight) 0.94f else 0.06f) - puckX)

                    when {
                        actionRoll < 0.36f && distToOppGoal > 0.22f -> {
                            val passX = (memberX[teammateIdx] + memberVx[teammateIdx] * 0.25f).coerceIn(minX + 0.06f, maxX - 0.06f)
                            val passY = (memberY[teammateIdx] + memberVy[teammateIdx] * 0.25f).coerceIn(minY + 0.06f, maxY - 0.06f)
                            val px = passX - puckX
                            val py = passY - puckY
                            val pLen = hypot(px, py).coerceAtLeast(0.001f)
                            val passSpeed = randRange(0.26f, 0.38f)
                            puckVx = (px / pLen) * passSpeed
                            puckVy = (py / pLen) * passSpeed
                        }
                        actionRoll < 0.54f -> {
                            val bankTop = rng.nextBoolean()
                            val bankX = (puckX + attackDir * randRange(0.16f, 0.32f)).coerceIn(minX + 0.08f, maxX - 0.08f)
                            val bankY = if (bankTop) minY else maxY
                            val bx = bankX - puckX
                            val by = bankY - puckY
                            val bLen = hypot(bx, by).coerceAtLeast(0.001f)
                            val bankSpeed = randRange(0.28f, 0.42f)
                            puckVx = (bx / bLen) * bankSpeed
                            puckVy = (by / bLen) * bankSpeed
                        }
                        actionRoll < 0.72f -> {
                            val weaveDir = if (rng.nextBoolean()) 1f else -1f
                            puckVx = attackDir * randRange(0.15f, 0.25f)
                            puckVy = weaveDir * randRange(0.10f, 0.20f)
                        }
                        else -> {
                            val goalX = if (attacksRight) 0.96f else 0.04f
                            val targetY = when (rng.nextInt(3)) {
                                0 -> randRange(goalYTop - 0.02f, goalYTop + 0.05f)
                                1 -> randRange(goalYBot - 0.05f, goalYBot + 0.02f)
                                else -> randRange(goalYTop, goalYBot)
                            }
                            val gx = goalX - puckX
                            val gy = targetY - puckY
                            val gd = hypot(gx, gy).coerceAtLeast(0.001f)
                            val shootSpeed = randRange(0.29f, 0.49f)
                            puckVx = (gx / gd) * shootSpeed
                            puckVy = (gy / gd) * shootSpeed + randRange(-0.07f, 0.07f)
                        }
                    }
                }
            }
        }
    }

    private fun updatePolarBear(dt: Float) {
        when (bearPhase) {
            PolarBearPhase.WAITING -> {
                if (bearWaitTimer < Float.MAX_VALUE * 0.5f) {
                    bearWaitTimer -= dt
                    if (bearWaitTimer <= 0f) {
                        spawnPolarBearRandomly()
                    }
                }
            }
            PolarBearPhase.ENTERING -> {
                bearPhaseTimer += dt
                val dx = bearTargetX - bearX
                val dy = bearTargetY - bearY
                val dist = hypot(dx, dy)
                val speed = 0.22f
                if (dist <= speed * dt + 0.02f || bearPhaseTimer > 4.2f) {
                    bearPhase = PolarBearPhase.ROARING
                    bearPhaseTimer = 0f
                    bearRoarProgress = 0f
                    triggerScareOnAllMembers()
                } else {
                    bearX += (dx / dist) * speed * dt
                    bearY += (dy / dist) * speed * dt
                    bearFacingLeft = dx < 0f
                }
            }
            PolarBearPhase.ROARING -> {
                bearPhaseTimer += dt
                bearRoarProgress = (bearPhaseTimer / 1.05f).coerceIn(0f, 1f)
                if (bearPhaseTimer >= 1.1f) {
                    bearPhase = PolarBearPhase.LEAVING
                    bearPhaseTimer = 0f
                }
            }
            PolarBearPhase.LEAVING -> {
                bearPhaseTimer += dt
                val dx = bearExitX - bearX
                val dy = bearExitY - bearY
                val dist = hypot(dx, dy)
                val speed = 0.25f
                if (dist <= speed * dt + 0.02f || bearPhaseTimer > 5.0f) {
                    bearPhase = PolarBearPhase.WAITING
                    bearVisitCountThisScene++
                    scareActive = false
                    scarePulseRadius = 0f
                    scareCooldownAfterBear = 2.0f
                    if (currentScene == WinterSceneType.ICE_HOCKEY) {
                        bearWaitTimer = scheduleNextPolarBear(currentScene, afterVisit = true)
                        hockeyPhase = HockeyMatchPhase.PLAYING
                        resetHockeyPositions(randomizeSides = true)
                    } else {
                        sceneEndAfterBear = true
                        bearWaitTimer = Float.MAX_VALUE
                    }
                } else {
                    bearX += (dx / dist) * speed * dt
                    bearY += (dy / dist) * speed * dt
                    bearFacingLeft = dx < 0f
                }
            }
        }
    }

    private fun spawnPolarBearRandomly() {
        val entrySide = rng.nextInt(4)
        when (entrySide) {
            0 -> {
                bearX = -0.18f
                bearY = randRange(0.32f, 0.78f)
                bearExitX = 1.22f
                bearExitY = randRange(0.30f, 0.80f)
            }
            1 -> {
                bearX = 1.18f
                bearY = randRange(0.32f, 0.78f)
                bearExitX = -0.22f
                bearExitY = randRange(0.30f, 0.80f)
            }
            2 -> {
                bearX = randRange(0.14f, 0.42f)
                bearY = -0.18f
                bearExitX = 1.20f
                bearExitY = randRange(0.45f, 0.84f)
            }
            else -> {
                bearX = randRange(0.58f, 0.86f)
                bearY = -0.18f
                bearExitX = -0.20f
                bearExitY = randRange(0.45f, 0.84f)
            }
        }

        val focusX = when (currentScene) {
            WinterSceneType.IGLOO_BUILDERS -> iglooX
            WinterSceneType.ICE_FISHING -> fishingHoleX
            WinterSceneType.ICE_HOCKEY -> puckX
            else -> randRange(0.34f, 0.66f)
        }
        val focusY = when (currentScene) {
            WinterSceneType.IGLOO_BUILDERS -> iglooY - 0.08f
            WinterSceneType.ICE_FISHING -> fishingHoleY - 0.05f
            WinterSceneType.ICE_HOCKEY -> puckY
            else -> randRange(0.42f, 0.72f)
        }
        bearTargetX = (focusX + randRange(-0.14f, 0.14f)).coerceIn(0.24f, 0.76f)
        bearTargetY = (focusY + randRange(-0.10f, 0.10f)).coerceIn(0.34f, 0.76f)
        bearFacingLeft = bearTargetX < bearX
        bearPhase = PolarBearPhase.ENTERING
        bearPhaseTimer = 0f
    }

    /** Manually trigger a hockey score transition for deterministic unit tests. */
    internal fun triggerHockeyScoreForTest(red: Int, blue: Int, scoringTeam: Int) {
        redScore = red
        blueScore = blue
        handleHockeyGoalScored(scoringTeam)
    }

    /** Manually trigger polar bear scare (used by unit tests to verify deterministic scatter behavior). */
    internal fun triggerPolarBearNowForTest(fromX: Float = 0.50f, fromY: Float = 0.56f) {
        bearX = fromX
        bearY = fromY
        bearTargetX = fromX
        bearTargetY = fromY
        bearExitX = 1.25f
        bearExitY = fromY
        bearPhase = PolarBearPhase.ROARING
        bearPhaseTimer = 0f
        triggerScareOnAllMembers()
    }

    private fun triggerScareOnAllMembers() {
        scareActive = true
        scarePulseRadius = 0.04f
        val count = when (currentScene) {
            WinterSceneType.ICE_HOCKEY -> 6
            WinterSceneType.ICE_FISHING -> 1
            WinterSceneType.PENGUIN_SQUAD -> penguinCount
            else -> 3
        }
        for (i in 0 until count) {
            var dx = memberX[i] - bearX
            var dy = memberY[i] - bearY
            if (hypot(dx, dy) < 0.03f) {
                dx = if (i % 2 == 0) -1f else 1f
                dy = randRange(-0.5f, 0.5f)
            }
            val baseAngle = atan2(dy, dx)
            val angle = baseAngle + randRange(-0.35f, 0.35f)
            memberEscapeAngle[i] = angle
            val panicSpeed = randRange(0.50f, 0.74f)
            memberVx[i] = cos(angle) * panicSpeed
            memberVy[i] = sin(angle) * panicSpeed
            memberFacingLeft[i] = memberVx[i] < 0f
            memberPanicTimer[i] = 3.0f
            if (i < 3) {
                shortSceneScared[i] = true
                shortSceneEscapeX[i] = memberX[i]
                shortSceneEscapeY[i] = memberY[i]
            }
        }
        if (currentScene == WinterSceneType.ICE_FISHING) {
            fisherScared = true
            fisherEscapeX = memberX[0]
            fisherEscapeY = memberY[0]
        }
    }

    private fun updateScaredEscape(dt: Float) {
        val count = when (currentScene) {
            WinterSceneType.ICE_HOCKEY -> 6
            WinterSceneType.ICE_FISHING -> 1
            WinterSceneType.PENGUIN_SQUAD -> penguinCount
            else -> 3
        }
        for (i in 0 until count) {
            memberX[i] += memberVx[i] * dt
            memberY[i] += memberVy[i] * dt
            memberFacingLeft[i] = memberVx[i] < 0f
            memberPanicTimer[i] = max(0f, memberPanicTimer[i] - dt)
            if (i < 3) {
                shortSceneEscapeX[i] = memberX[i]
                shortSceneEscapeY[i] = memberY[i]
            }
        }
        if (fisherScared) {
            fisherEscapeX = memberX[0]
            fisherEscapeY = memberY[0]
        }
    }

    private fun randRange(minVal: Float, maxVal: Float): Float =
        minVal + rng.nextFloat() * (maxVal - minVal)

    companion object {
        private val COAT_PALETTES = arrayOf(
            0xFFF5EFE6L to 0xFFD6C7B2L, // Cream parka
            0xFF42A5F5L to 0xFF1565C0L, // Sky blue
            0xFFEF5350L to 0xFFC62828L, // Berry red
            0xFF66BB6AL to 0xFF2E7D32L, // Pine green
            0xFFFFA726L to 0xFFE65100L, // Amber orange
            0xFFAB47BCL to 0xFF6A1B9AL, // Plum purple
            0xFF26C6DAL to 0xFF00838FL, // Glacier teal
            0xFFEC407AL to 0xFFAD1457L, // Rose magenta
            0xFF8D6E63L to 0xFF5D4037L, // Cocoa brown
            0xFFFFCA28L to 0xFFF57F17L  // Mustard gold
        )

        private val PANTS_PALETTES = longArrayOf(
            0xFF1E2D3DL, 0xFF263238L, 0xFF37474FL, 0xFF3E2723L, 0xFF283593L, 0xFF455A64L
        )

        private val HAT_PALETTES = longArrayOf(
            0xFFE53935L, 0xFFFFCA28L, 0xFF26A69AL, 0xFFEC407AL, 0xFFAB47BCL, 0xFF1E88E5L, 0xFFFF7043L
        )

        private val SCARF_PALETTES = longArrayOf(
            0xFFD32F2FL, 0xFFFFCA28L, 0xFF66BB6AL, 0xFF4FC3F7L, 0xFFFFFFFFL, 0xFFFF8A65L, 0xFFCE93D8L
        )

        private val SKIN_PALETTES = longArrayOf(
            0xFFFFDBBEL, 0xFFFAD1AFL, 0xFFDFB08CL, 0xFFC68E65L, 0xFFFFE5D0L
        )

        private val KITE_PALETTES = arrayOf(
            0xFFE53935L to 0xFFFFCA28L, // Red & Gold
            0xFFFFA726L to 0xFFFFEE58L, // Orange & Lemon
            0xFF26C6DAL to 0xFFAB47BCL, // Cyan & Violet
            0xFF66BB6AL to 0xFFE8F5E9L, // Emerald & Mint
            0xFFEC407AL to 0xFF81D4FAL, // Pink & Sky
            0xFF5C6BC0L to 0xFFFFD54FL  // Indigo & Amber
        )
    }
}
