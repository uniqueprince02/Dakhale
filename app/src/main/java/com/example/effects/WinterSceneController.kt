package com.example.effects

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal enum class WinterSceneType(val defaultDurationSec: Float) {
    SKATERS(12.5f),
    KITE_KIDS(12.5f),
    IGLOO_BUILDERS(14.0f),
    ICE_FISHING(14.0f),
    ICE_HOCKEY(120.0f) // Full 2 minutes continuous match
}

internal enum class PolarBearPhase {
    WAITING,
    ENTERING,
    ROARING,
    LEAVING
}

/**
 * Pure Kotlin, zero-allocation-per-tick simulation for the Home card winter frozen-glass scenes.
 * Every scene randomizes its anchor positions, entry edges, motion curves, and polar bear visits
 * so playback always feels live rather than like a looping video clip.
 */
internal class WinterSceneController(
    seed: Long = System.nanoTime()
) {
    private val rng = Random(seed)

    // Shuffled bag so scenes play in a fresh random order without immediate repeats
    private val sceneBag = mutableListOf<WinterSceneType>()

    var currentScene: WinterSceneType = WinterSceneType.SKATERS
        private set
    var sceneElapsedSec: Float = 0f
        private set
    var totalElapsedSec: Float = 0f
        private set

    // Randomized per-scene parameters (normalized 0..1 coordinates)
    var iglooX: Float = 0.50f
        private set
    var iglooY: Float = 0.76f
        private set
    var fishingHoleX: Float = 0.62f
        private set
    var fishingHoleY: Float = 0.68f
        private set
    var fishingSideSign: Float = 1f // +1 lid slides right / fisher on left; -1 mirrored
        private set
    var kiteEnterFromRight: Boolean = true
        private set
    var kiteBaseY: Float = 0.67f
        private set
    var skaterStartFromRight = BooleanArray(3)
    var skaterAmp = FloatArray(3)
    var skaterFreq = FloatArray(3)
    var skaterBaseY = FloatArray(3)
    var skaterPhase = FloatArray(3)

    // Shared member panic state (up to 6 members: 3 for short scenes, 6 for 3v3 hockey)
    val maxMembers = 6
    val memberX = FloatArray(maxMembers)
    val memberY = FloatArray(maxMembers)
    val memberVx = FloatArray(maxMembers)
    val memberVy = FloatArray(maxMembers)
    val memberFacingLeft = BooleanArray(maxMembers)
    val memberPanicTimer = FloatArray(maxMembers)
    val memberEscapeAngle = FloatArray(maxMembers)

    // Circular trail buffers for smooth 2-line parallel skate tracks (6 members × 20 samples)
    val trailCapacity = 20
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
    private var kickoffResetTimer = 0f
    private var hockeyStuckTimer = 0f
    private var hockeyAIUpdateAccum = 0f
    private val playerRoleOffsetX = FloatArray(6)
    private val playerRoleOffsetY = FloatArray(6)
    private val playerSpeedFactor = FloatArray(6) { 1f }
    private val playerTouchCooldown = FloatArray(6)
    private val playerDecisionTimer = FloatArray(6)
    private val playerIntent = IntArray(6) // 0=auto, 1=open-lane, 2=screen-goalie, 3=defend-slot, 4=flank-rush
    private val skaterStridePhase = FloatArray(3)

    // Polar bear state (can interrupt ANY scene at random time and from random edge)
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

    // Igloo / Fishing builders panic scatter offsets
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

    private fun refillSceneBag() {
        val all = WinterSceneType.entries.toMutableList()
        all.shuffle(rng)
        // Avoid repeating the previous scene immediately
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

        for (i in 0 until maxMembers) {
            memberPanicTimer[i] = 0f
        }
        for (i in 0..2) {
            shortSceneScared[i] = false
        }
        fisherScared = false

        when (scene) {
            WinterSceneType.SKATERS -> {
                for (i in 0..2) {
                    skaterStartFromRight[i] = rng.nextBoolean()
                    skaterBaseY[i] = randRange(0.32f, 0.78f)
                    skaterAmp[i] = randRange(0.10f, 0.24f)
                    skaterFreq[i] = randRange(1.0f, 2.2f)
                    skaterPhase[i] = randRange(0f, PI.toFloat() * 2f)
                }
            }
            WinterSceneType.KITE_KIDS -> {
                kiteEnterFromRight = rng.nextBoolean()
                kiteBaseY = randRange(0.56f, 0.76f)
            }
            WinterSceneType.IGLOO_BUILDERS -> {
                iglooX = randRange(0.32f, 0.68f)
                iglooY = randRange(0.68f, 0.84f)
            }
            WinterSceneType.ICE_FISHING -> {
                fishingHoleX = randRange(0.34f, 0.70f)
                fishingHoleY = randRange(0.58f, 0.78f)
                fishingSideSign = if (fishingHoleX > 0.52f) 1f else -1f
            }
            WinterSceneType.ICE_HOCKEY -> {
                redScore = 0
                blueScore = 0
                lastGoalTeam = -1
                goalFlashTimer = 0f
                kickoffResetTimer = 0f
                hockeyStuckTimer = 0f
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
                // During a 2-minute match, surprise the players once in ~55% of matches after a long build-up.
                return if (!bearVisitedLastScene && rng.nextFloat() < 0.55f) {
                    randRange(38.0f, 68.0f)
                } else if (rng.nextFloat() < 0.35f) {
                    randRange(46.0f, 78.0f)
                } else {
                    Float.MAX_VALUE
                }
            }
            // Rare second visit at most once more during the same 2-minute match.
            return if (bearVisitCountThisScene < 2 && rng.nextFloat() < 0.25f) {
                randRange(42.0f, 62.0f)
            } else {
                Float.MAX_VALUE
            }
        }

        // Short scenes: occasional surprise only (~28% chance on eligible scenes, never back-to-back).
        if (afterVisit || bearVisitedLastScene || rng.nextFloat() >= 0.28f) {
            return Float.MAX_VALUE
        }
        return when (scene) {
            WinterSceneType.SKATERS -> randRange(3.6f, 7.6f)
            WinterSceneType.KITE_KIDS -> randRange(3.8f, 7.8f)
            WinterSceneType.IGLOO_BUILDERS -> randRange(5.0f, 9.2f)
            WinterSceneType.ICE_FISHING -> randRange(4.8f, 9.0f)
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

        val formation = rng.nextInt(4) // 0=balanced, 1=high-press, 2=wide-wings, 3=scramble
        val j = if (randomizeSides) 0.065f else 0.035f
        val leftSide: Array<Pair<Float, Float>>
        val rightSide: Array<Pair<Float, Float>>
        when (formation) {
            1 -> { // High press
                leftSide = arrayOf(0.20f to 0.56f, 0.42f to 0.38f, 0.40f to 0.72f)
                rightSide = arrayOf(0.80f to 0.56f, 0.58f to 0.36f, 0.60f to 0.74f)
            }
            2 -> { // Wide wings
                leftSide = arrayOf(0.16f to 0.55f, 0.32f to 0.30f, 0.33f to 0.80f)
                rightSide = arrayOf(0.84f to 0.55f, 0.68f to 0.30f, 0.67f to 0.80f)
            }
            3 -> { // Scrambled loose drop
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
            else -> { // Balanced staggered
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

        // Update current scene motion first
        when (currentScene) {
            WinterSceneType.ICE_HOCKEY -> updateIceHockey(dt)
            WinterSceneType.SKATERS -> updateSkaters(dt)
            WinterSceneType.KITE_KIDS -> updateKiteKids(dt)
            WinterSceneType.IGLOO_BUILDERS -> updateIglooBuilders(dt)
            WinterSceneType.ICE_FISHING -> updateIceFishing(dt)
        }

        // Update random Polar Bear roaming & scare panic cycle
        updatePolarBear(dt)

        // Update fleeing trajectories if bear scared everyone
        if (scareActive) {
            scarePulseRadius = (scarePulseRadius + dt * 0.72f).coerceAtMost(1.2f)
            updateScaredEscape(dt)
        }

        // Record dual-line skate trail samples smoothly for ALL moving members on ice
        trailSampleAccum += dt
        if (trailSampleAccum >= 0.032f) {
            trailSampleAccum = 0f
            val activeCount = when (currentScene) {
                WinterSceneType.ICE_HOCKEY -> 6
                WinterSceneType.ICE_FISHING -> 1
                else -> 3
            }
            for (i in 0 until activeCount) {
                pushTrailSample(i, memberX[i], memberY[i])
            }
        }

        // Scene transition check (never cuts off polar bear mid-visit)
        val allowAutoAdvance = bearPhase == PolarBearPhase.WAITING && scareCooldownAfterBear <= 0f
        if (sceneEndAfterBear && allowAutoAdvance) {
            bearVisitedLastScene = bearVisitCountThisScene > 0
            startScene(drawNextScene())
        } else if (allowAutoAdvance && sceneElapsedSec >= currentScene.defaultDurationSec) {
            bearVisitedLastScene = bearVisitCountThisScene > 0
            startScene(drawNextScene())
        }
    }

    private fun updateSkaters(dt: Float) {
        val dur = currentScene.defaultDurationSec
        val rawU = (sceneElapsedSec / dur).coerceIn(0f, 1.05f)
        for (i in 0..2) {
            if (shortSceneScared[i]) continue
            val stagger = i * 0.06f
            val baseU = (rawU - stagger).coerceIn(0f, 1f)
            // Organic push-and-glide cadence (gentle surges like real ice skating strokes!)
            skaterStridePhase[i] = baseU * (2.6f + skaterFreq[i] * 0.8f) * PI.toFloat() + skaterPhase[i]
            val glideSurge = sin(skaterStridePhase[i]) * 0.016f
            val u = (baseU + glideSurge).coerceIn(0f, 1f)
            val fromRight = skaterStartFromRight[i]
            val targetX = if (fromRight) 1.08f - u * 1.16f else -0.08f + u * 1.16f
            // Sweeping S-carve across the frozen pond
            val carveWave = sin(u * skaterFreq[i] * PI.toFloat() * 1.15f + skaterPhase[i]) * skaterAmp[i] +
                cos(u * skaterFreq[i] * PI.toFloat() * 2.1f + skaterPhase[i]) * (skaterAmp[i] * 0.22f)
            val targetY = (skaterBaseY[i] + carveWave).coerceIn(0.24f, 0.86f)
            memberVx[i] = ((targetX - memberX[i]) / dt).coerceIn(-0.45f, 0.45f)
            memberVy[i] = ((targetY - memberY[i]) / dt).coerceIn(-0.45f, 0.45f)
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
        val p = (sceneElapsedSec / currentScene.defaultDurationSec).coerceIn(0f, 1f)
        val baseGroupX = when {
            p < 0.25f -> if (kiteEnterFromRight) 1.08f - (p / 0.25f) * 0.44f else -0.18f + (p / 0.25f) * 0.46f
            p < 0.72f -> if (kiteEnterFromRight) 0.64f - ((p - 0.25f) / 0.47f) * 0.28f else 0.28f + ((p - 0.25f) / 0.47f) * 0.30f
            else -> if (kiteEnterFromRight) 0.36f + ((p - 0.72f) / 0.28f) * 0.78f else 0.58f - ((p - 0.72f) / 0.28f) * 0.78f
        }
        val dxs = floatArrayOf(0f, 0.11f, 0.22f)
        val dys = floatArrayOf(0f, 0.06f, -0.05f)
        for (i in 0..2) {
            if (shortSceneScared[i]) continue
            val carveY = sin(totalElapsedSec * 2.2f + i * 1.9f) * 0.025f
            val nx = baseGroupX + dxs[i]
            val ny = (kiteBaseY + dys[i] + carveY).coerceIn(0.46f, 0.82f)
            memberVx[i] = ((nx - memberX[i]) / dt).coerceIn(-0.45f, 0.45f)
            memberVy[i] = ((ny - memberY[i]) / dt).coerceIn(-0.45f, 0.45f)
            if (abs(memberVx[i]) > 0.018f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }
            memberX[i] = nx
            memberY[i] = ny
            shortSceneOrigX[i] = nx
            shortSceneOrigY[i] = ny
        }
    }

    private fun updateIglooBuilders(dt: Float) {
        val p = (sceneElapsedSec / currentScene.defaultDurationSec).coerceIn(0f, 1f)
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
            memberVx[i] = ((nx - memberX[i]) / dt).coerceIn(-0.45f, 0.45f)
            memberVy[i] = ((ny - memberY[i]) / dt).coerceIn(-0.45f, 0.45f)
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
        val p = (sceneElapsedSec / currentScene.defaultDurationSec).coerceIn(0f, 1f)
        val walkIn = ((p - 0.04f) / 0.18f).coerceIn(0f, 1f)
        val walkOut = if (p > 0.88f) ((p - 0.88f) / 0.12f) else 0f
        val targetX = fishingHoleX - fishingSideSign * 0.14f
        val offset = (1f - walkIn) * 0.38f + walkOut * 0.42f
        val nx = targetX - fishingSideSign * offset
        memberVx[0] = ((nx - memberX[0]) / dt).coerceIn(-0.45f, 0.45f)
        memberVy[0] = ((fishingHoleY - memberY[0]) / dt).coerceIn(-0.45f, 0.45f)
        memberFacingLeft[0] = fishingSideSign < 0f
        memberX[0] = nx
        memberY[0] = fishingHoleY
        shortSceneOrigX[0] = nx
        shortSceneOrigY[0] = fishingHoleY
    }

    private fun updateIceHockey(dt: Float) {
        if (kickoffResetTimer > 0f && !scareActive) {
            kickoffResetTimer = (kickoffResetTimer - dt).coerceAtLeast(0f)
            if (kickoffResetTimer == 0f) {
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

        // Occasional dynamic ice-wide shuffle so pace ebbs and flows organically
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

        // Rink boundaries (normalized inside the frosted card)
        val minX = 0.07f
        val maxX = 0.93f
        val minY = 0.24f
        val maxY = 0.86f
        val goalYTop = 0.45f
        val goalYBot = 0.67f

        // Move puck smoothly with gentle ice friction
        puckX += puckVx * dt
        puckY += puckVy * dt
        val friction = 1f - (0.34f * dt).coerceAtMost(0.25f)
        puckVx *= friction
        puckVy *= friction

        // Keep puck lively if it stalls in a corner or slows down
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

        // Bounce off top & bottom boards with slight organic spin/deflection
        if (puckY < minY) {
            puckY = minY
            puckVy = abs(puckVy) * randRange(0.82f, 0.98f)
            puckVx += randRange(-0.04f, 0.04f)
        } else if (puckY > maxY) {
            puckY = maxY
            puckVy = -abs(puckVy) * randRange(0.82f, 0.98f)
            puckVx += randRange(-0.04f, 0.04f)
        }

        // Left / right nets & goal scoring detection (honors randomized attacking ends)
        val leftGoalDefendedByRed = redAttacksRight
        if (puckX < minX + 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                if (leftGoalDefendedByRed) {
                    blueScore++
                    lastGoalTeam = 1
                } else {
                    redScore++
                    lastGoalTeam = 0
                }
                goalFlashTimer = 1.6f
                kickoffResetTimer = randRange(0.95f, 1.55f)
                return
            } else {
                puckX = minX + 0.02f
                puckVx = abs(puckVx) * randRange(0.80f, 0.96f)
                puckVy += randRange(-0.05f, 0.05f)
            }
        } else if (puckX > maxX - 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                if (leftGoalDefendedByRed) {
                    redScore++
                    lastGoalTeam = 0
                } else {
                    blueScore++
                    lastGoalTeam = 1
                }
                goalFlashTimer = 1.6f
                kickoffResetTimer = randRange(0.95f, 1.55f)
                return
            } else {
                puckX = maxX - 0.02f
                puckVx = -abs(puckVx) * randRange(0.80f, 0.96f)
                puckVy += randRange(-0.05f, 0.05f)
            }
        }

        if (scareActive) return // Scared escape steering handles all 6 players

        // Choose closest chaser on each team to contest the puck dynamically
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

        // Update all 6 players (Team Red = 0..2, Team Blue = 3..5)
        for (i in 0..5) {
            val isRed = i < 3
            val attacksRight = if (isRed) redAttacksRight else !redAttacksRight
            val isGoalie = (i == 0 || i == 3)
            val isChaser = (i == redChaser || i == blueChaser)
            val attackDir = if (attacksRight) 1f else -1f

            // Predict puck slightly ahead for natural carving interception arcs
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
                    // Add subtle weaving curve when racing to the puck
                    val weave = sin(totalElapsedSec * 3.8f + i * 2.3f) * 0.035f
                    tx = leadX
                    ty = (leadY + weave).coerceIn(minY + 0.04f, maxY - 0.04f)
                }
                else -> {
                    when (playerIntent[i]) {
                        1 -> { // Open passing lane ahead on the wing (steady offset — avoids per-frame jitter)
                            tx = (puckX + attackDir * 0.20f + playerRoleOffsetX[i] * 0.5f).coerceIn(minX + 0.08f, maxX - 0.08f)
                            ty = (if (puckY > 0.55f) 0.34f else 0.74f) + playerRoleOffsetY[i] * 0.25f
                        }
                        2 -> { // Screen the opposing goalie in front of the crease
                            tx = (if (attacksRight) 0.74f else 0.26f) + playerRoleOffsetX[i] * 0.35f
                            ty = (0.56f + playerRoleOffsetY[i] * 0.55f).coerceIn(goalYTop - 0.04f, goalYBot + 0.04f)
                        }
                        3 -> { // Fall back to defend slot
                            tx = (if (attacksRight) 0.34f else 0.66f) + playerRoleOffsetX[i] * 0.45f
                            ty = (0.56f + (puckY - 0.56f) * 0.6f).coerceIn(minY + 0.08f, maxY - 0.08f)
                        }
                        else -> { // Dynamic flank rush / diagonal cut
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
            // Slightly lower steering snap gives authentic ice-skating glide drift & carving turns!
            val steer = (3.1f * dt).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * steer
            memberVy[i] += (desiredVy - memberVy[i]) * steer

            // Soft separation so teammates/opponents never stack on top of each other
            for (j in 0..5) {
                if (i == j) continue
                val sx = memberX[i] - memberX[j]
                val sy = memberY[i] - memberY[j]
                val sd = hypot(sx, sy)
                if (sd in 0.0001f..0.095f) {
                    val push = ((0.095f - sd) / 0.095f) * 0.24f * dt
                    memberVx[i] += (sx / sd) * push
                    memberVy[i] += (sy / sd) * push
                }
            }

            memberX[i] = (memberX[i] + memberVx[i] * dt).coerceIn(minX, maxX)
            memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(minY, maxY)
            if (abs(memberVx[i]) > 0.032f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }

            // Dynamic puck actions: pass to teammate, bank off boards, deke-carry, goalie deflection, or shoot!
            val pd = hypot(memberX[i] - puckX, memberY[i] - puckY)
            if (pd < 0.058f && playerTouchCooldown[i] <= 0f) {
                playerTouchCooldown[i] = randRange(0.24f, 0.45f)
                if (isGoalie) {
                    // Goalie clears/rebounds out at a wild realistic angle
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
                        // Teammate pass (real 3v3 passing play!)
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
                        // Bank shot off top or bottom boards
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
                        // Deke / short carry weave
                        actionRoll < 0.72f -> {
                            val weaveDir = if (rng.nextBoolean()) 1f else -1f
                            puckVx = attackDir * randRange(0.15f, 0.25f)
                            puckVy = weaveDir * randRange(0.10f, 0.20f)
                        }
                        // Slap-shot or wrist shot toward a random corner of the opposing net!
                        else -> {
                            val goalX = if (attacksRight) 0.96f else 0.04f
                            val targetY = when (rng.nextInt(3)) {
                                0 -> randRange(goalYTop - 0.02f, goalYTop + 0.05f) // top corner
                                1 -> randRange(goalYBot - 0.05f, goalYBot + 0.02f) // bottom corner
                                else -> randRange(goalYTop, goalYBot) // center/five-hole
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
                        // In 2-minute hockey, players skate back in and continue playing!
                        bearWaitTimer = scheduleNextPolarBear(currentScene, afterVisit = true)
                        resetHockeyPositions(randomizeSides = true)
                    } else {
                        // Short scenes move to a fresh random scene after everyone runs off!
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
        // Choose one of 4 random entry edges (left, right, top-left, top-right)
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

        // Aim roughly near the active characters so the scare always connects!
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
        val count = if (currentScene == WinterSceneType.ICE_HOCKEY) 6 else 3
        for (i in 0 until count) {
            var dx = memberX[i] - bearX
            var dy = memberY[i] - bearY
            if (hypot(dx, dy) < 0.03f) {
                dx = if (i % 2 == 0) -1f else 1f
                dy = randRange(-0.5f, 0.5f)
            }
            val baseAngle = kotlin.math.atan2(dy, dx)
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
        val count = if (currentScene == WinterSceneType.ICE_HOCKEY) 6 else 3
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
}
