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

    // Circular trail buffers for smooth fading blade trails (6 skaters max × 14 samples)
    val trailCapacity = 14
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
    private var kickoffResetTimer = 0f
    private var hockeyStuckTimer = 0f
    private var hockeyAIUpdateAccum = 0f
    private val playerRoleOffsetX = FloatArray(6)
    private val playerRoleOffsetY = FloatArray(6)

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
        puckX = 0.50f
        puckY = randRange(0.46f, 0.66f)
        val shotAngle = randRange(-0.85f, 0.85f) + (if (rng.nextBoolean()) 0f else PI.toFloat())
        val speed = randRange(0.14f, 0.22f)
        puckVx = cos(shotAngle) * speed
        puckVy = sin(shotAngle) * speed * 0.6f

        val j = if (randomizeSides) 0.05f else 0.03f
        // Team Red (0..2) defends left net (x=0.10), attacks right net (x=0.90)
        val redBase = arrayOf(
            0.18f to 0.58f, // Defender / goalie
            0.35f to 0.42f, // Top winger
            0.37f to 0.72f  // Bottom winger
        )
        // Team Blue (3..5) defends right net, attacks left net
        val blueBase = arrayOf(
            0.82f to 0.58f, // Defender / goalie
            0.65f to 0.42f, // Top winger
            0.63f to 0.72f  // Bottom winger
        )
        for (i in 0..2) {
            val (rx, ry) = redBase[i]
            memberX[i] = rx + randRange(-j, j)
            memberY[i] = (ry + randRange(-j, j)).coerceIn(0.28f, 0.82f)
            memberVx[i] = 0f
            memberVy[i] = 0f
            memberFacingLeft[i] = false
            playerRoleOffsetX[i] = randRange(-0.08f, 0.08f)
            playerRoleOffsetY[i] = randRange(-0.10f, 0.10f)

            val (bx, by) = blueBase[i]
            val bi = i + 3
            memberX[bi] = bx + randRange(-j, j)
            memberY[bi] = (by + randRange(-j, j)).coerceIn(0.28f, 0.82f)
            memberVx[bi] = 0f
            memberVy[bi] = 0f
            memberFacingLeft[bi] = true
            playerRoleOffsetX[bi] = randRange(-0.08f, 0.08f)
            playerRoleOffsetY[bi] = randRange(-0.10f, 0.10f)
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

        // Record blade trail samples at steady rate for smooth non-allocating trails
        trailSampleAccum += dt
        if (trailSampleAccum >= 0.045f) {
            trailSampleAccum = 0f
            val activeCount = if (currentScene == WinterSceneType.ICE_HOCKEY) 6 else 3
            for (i in 0 until activeCount) {
                if (currentScene == WinterSceneType.SKATERS || currentScene == WinterSceneType.ICE_HOCKEY) {
                    pushTrailSample(i, memberX[i], memberY[i])
                }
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
            val stagger = i * 0.05f
            val u = (rawU - stagger).coerceIn(0f, 1f)
            val fromRight = skaterStartFromRight[i]
            val targetX = if (fromRight) 1.08f - u * 1.16f else -0.08f + u * 1.16f
            val targetY = (skaterBaseY[i] + sin(u * skaterFreq[i] * PI.toFloat() + skaterPhase[i]) * skaterAmp[i])
                .coerceIn(0.24f, 0.86f)
            memberFacingLeft[i] = targetX < memberX[i]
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
            val nx = baseGroupX + dxs[i]
            val ny = (kiteBaseY + dys[i]).coerceIn(0.46f, 0.82f)
            memberFacingLeft[i] = nx < memberX[i]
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
            val carryCycle = (totalElapsedSec * 0.62f + i * 0.37f) % 1f
            val walkOffset = if (celebrate) {
                dists[i] * 0.70f
            } else {
                val ping = if (carryCycle < 0.5f) carryCycle * 2f else (1f - carryCycle) * 2f
                0.10f + ping * (dists[i] - 0.08f)
            }
            val nx = (iglooX + sides[i] * walkOffset).coerceIn(0.08f, 0.92f)
            val ny = iglooY
            memberFacingLeft[i] = (sides[i] > 0f && carryCycle < 0.5f) || (sides[i] < 0f && carryCycle >= 0.5f)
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

        // Update dynamic open-ice roam targets periodically
        hockeyAIUpdateAccum += dt
        if (hockeyAIUpdateAccum >= 1.8f) {
            hockeyAIUpdateAccum = 0f
            for (i in 0..5) {
                playerRoleOffsetX[i] = randRange(-0.10f, 0.10f)
                playerRoleOffsetY[i] = randRange(-0.15f, 0.15f)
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
        val friction = 1f - (0.35f * dt).coerceAtMost(0.25f)
        puckVx *= friction
        puckVy *= friction

        // Keep puck lively if it ever slows down while players are active
        val puckSpeed = hypot(puckVx, puckVy)
        if (!scareActive && puckSpeed < 0.03f) {
            hockeyStuckTimer += dt
            if (hockeyStuckTimer > 1.2f) {
                hockeyStuckTimer = 0f
                val a = randRange(0f, PI.toFloat() * 2f)
                puckVx = cos(a) * 0.16f
                puckVy = sin(a) * 0.12f
            }
        } else {
            hockeyStuckTimer = 0f
        }

        // Bounce off top & bottom boards
        if (puckY < minY) {
            puckY = minY
            puckVy = abs(puckVy) * 0.9f
        } else if (puckY > maxY) {
            puckY = maxY
            puckVy = -abs(puckVy) * 0.9f
        }

        // Left / right nets & goal scoring detection
        if (puckX < minX + 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                blueScore++
                lastGoalTeam = 1
                goalFlashTimer = 1.6f
                kickoffResetTimer = 1.2f
                return
            } else {
                puckX = minX + 0.02f
                puckVx = abs(puckVx) * 0.9f
            }
        } else if (puckX > maxX - 0.02f) {
            if (puckY in goalYTop..goalYBot && !scareActive) {
                redScore++
                lastGoalTeam = 0
                goalFlashTimer = 1.6f
                kickoffResetTimer = 1.2f
                return
            } else {
                puckX = maxX - 0.02f
                puckVx = -abs(puckVx) * 0.9f
            }
        }

        if (scareActive) return // Scared escape steering handles all 6 players

        // Choose closest chaser on each team to pursue the puck so play feels organized & fun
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
            val isGoalie = (i == 0 || i == 3)
            val isChaser = (i == redChaser || i == blueChaser)

            val tx: Float
            val ty: Float
            when {
                isGoalie -> {
                    tx = if (isRed) 0.16f + playerRoleOffsetX[i] * 0.25f else 0.84f + playerRoleOffsetX[i] * 0.25f
                    ty = puckY.coerceIn(goalYTop - 0.04f, goalYBot + 0.04f)
                }
                isChaser -> {
                    tx = puckX
                    ty = puckY
                }
                else -> {
                    // Support winger skates toward randomized attacking space
                    val lead = if (isRed) 0.14f else -0.14f
                    tx = (puckX + lead + playerRoleOffsetX[i]).coerceIn(minX + 0.08f, maxX - 0.08f)
                    ty = (puckY + playerRoleOffsetY[i] * 1.4f).coerceIn(minY + 0.06f, maxY - 0.06f)
                }
            }

            val dx = tx - memberX[i]
            val dy = ty - memberY[i]
            val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
            val maxSpeed = when {
                isGoalie -> 0.16f
                isChaser -> 0.25f
                else -> 0.20f
            }
            val desiredVx = (dx / dist) * min(maxSpeed, dist * 2.2f)
            val desiredVy = (dy / dist) * min(maxSpeed, dist * 2.2f)
            val steer = (3.8f * dt).coerceAtMost(1f)
            memberVx[i] += (desiredVx - memberVx[i]) * steer
            memberVy[i] += (desiredVy - memberVy[i]) * steer

            // Soft separation so teammates/opponents never stack on top of each other
            for (j in 0..5) {
                if (i == j) continue
                val sx = memberX[i] - memberX[j]
                val sy = memberY[i] - memberY[j]
                val sd = hypot(sx, sy)
                if (sd in 0.0001f..0.095f) {
                    val push = ((0.095f - sd) / 0.095f) * 0.22f * dt
                    memberVx[i] += (sx / sd) * push
                    memberVy[i] += (sy / sd) * push
                }
            }

            memberX[i] = (memberX[i] + memberVx[i] * dt).coerceIn(minX, maxX)
            memberY[i] = (memberY[i] + memberVy[i] * dt).coerceIn(minY, maxY)
            if (abs(memberVx[i]) > 0.015f) {
                memberFacingLeft[i] = memberVx[i] < 0f
            }

            // Shoot or pass puck when close enough!
            val pd = hypot(memberX[i] - puckX, memberY[i] - puckY)
            if (pd < 0.055f) {
                val goalX = if (isRed) 0.96f else 0.04f
                val goalTargetY = randRange(goalYTop, goalYBot)
                val gx = goalX - puckX
                val gy = goalTargetY - puckY
                val gd = hypot(gx, gy).coerceAtLeast(0.001f)
                val shootSpeed = randRange(0.28f, 0.44f)
                puckVx = (gx / gd) * shootSpeed
                puckVy = (gy / gd) * shootSpeed + randRange(-0.08f, 0.08f)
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
