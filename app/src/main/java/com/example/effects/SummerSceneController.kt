package com.example.effects

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class SummerActivity(val defaultDurationSec: Float, val label: String) {
    KITE_FLYING(46f, "Kite Flying"),
    ICE_CREAM_SELLER(38f, "Ice Cream Cart"),
    POOL_SWIMMING(42f, "Pool Swimming"),
    LAKE_FISHING(54f, "Lake Fishing"),
    FOOTBALL_MATCH(48f, "Football Match")
}

class SummerActor(val slot: Int) {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0.78f
    var startX: Float = 0f
    var targetX: Float = 0.5f
    var targetY: Float = 0.78f
    var facingRight: Boolean = true
    var phase: Float = 0f
    var locomotion: SeasonLocomotion = SeasonLocomotion.IDLE
    var accessory: SeasonAccessory = SeasonAccessory.NONE
    var appearance: SeasonCharacterAppearance = SeasonAppearanceRandomizer(1L).nextAppearance(SeasonId.SUMMER, slot)
    var kiteX: Float = 0.5f
    var kiteY: Float = 0.25f
    var kiteColorPrimary: Long = 0xFFEF5350L
    var kiteColorSecondary: Long = 0xFFFFCA28L
    var kiteFlying: Boolean = false
    var teamId: Int = 0
}

class SummerAmbientCloud(
    var x: Float,
    var y: Float,
    var widthFrac: Float,
    var speed: Float
)

class SummerButterfly(
    var x: Float,
    var y: Float,
    var baseY: Float,
    var speed: Float,
    var phase: Float,
    var colorArgb: Long
)

class SummerBird(
    var x: Float,
    var y: Float,
    var speed: Float,
    var phase: Float
)

/**
 * Pure Kotlin zero-GC simulation controller for the Summer Home card world.
 * Cycles through all 5 activities in randomized non-repeating order with configurable durations.
 */
class SummerSceneController(
    seed: Long = System.nanoTime(),
    private val activityDurationsSec: Map<SummerActivity, Float> = emptyMap(),
    var durationScale: Float = 1.0f
) {
    private val rng = Random(seed)
    private val randomizer = SeasonAppearanceRandomizer(seed xor 0x517cc1b727220a95L)
    private val bag = ShuffledActivityBag(SummerActivity.entries, rng)

    val actors = Array(4) { SummerActor(it) }
    val clouds = Array(3) { i ->
        SummerAmbientCloud(
            x = 0.14f + i * 0.34f,
            y = 0.13f + (i % 2) * 0.08f,
            widthFrac = 0.16f + (i % 2) * 0.05f,
            speed = 0.012f + i * 0.004f
        )
    }
    val butterflies = Array(4) { i ->
        val colors = longArrayOf(0xFFFFCA28L, 0xFFF48FB1L, 0xFF4FC3F7L, 0xFFFF8A65L)
        val by = 0.56f + (i % 3) * 0.09f
        SummerButterfly(
            x = 0.1f + i * 0.22f,
            y = by,
            baseY = by,
            speed = 0.04f + (i % 2) * 0.018f,
            phase = i * 1.7f,
            colorArgb = colors[i % colors.size]
        )
    }
    val birds = Array(3) { i ->
        SummerBird(
            x = 0.2f + i * 0.28f,
            y = 0.16f + (i % 2) * 0.07f,
            speed = 0.055f + i * 0.01f,
            phase = i * 2.1f
        )
    }

    var currentActivity: SummerActivity = SummerActivity.KITE_FLYING
        private set
    var activityElapsedSec: Float = 0f
        private set
    var activityDurationSec: Float = 46f
        private set
    var worldTimeSec: Float = 0f
        private set

    // Ice cream cart state
    var cartActive: Boolean = false
    var cartX: Float = -0.2f
    var cartY: Float = 0.80f
    var cartFacingRight: Boolean = true
    var cartWheelPhase: Float = 0f

    // Fishing state
    var fishBobberX: Float = 0.72f
    var fishBobberY: Float = 0.79f
    var fishCatchProgress: Float = 0f
    var fishCaughtCount: Int = 0
    private var nextFishTimer: Float = 5.5f

    // Football state
    var ballX: Float = 0.5f
    var ballY: Float = 0.81f
    var ballSpin: Float = 0f
    var ballOwnerSlot: Int = 0
    private var ballPassTimer: Float = 0f
    private var ballFromX: Float = 0.5f
    private var ballToX: Float = 0.5f
    private var ballInFlight: Boolean = false
    private var ballFlightProgress: Float = 0f

    // Track completed activities for verification/testing
    var completedActivityCount: Int = 0
        private set

    init {
        startNextActivity()
    }

    fun startActivity(activity: SummerActivity) {
        currentActivity = activity
        activityElapsedSec = 0f
        val base = activityDurationsSec[activity] ?: activity.defaultDurationSec
        activityDurationSec = (base * durationScale).coerceAtLeast(8f)

        val usedSigs = mutableSetOf<Int>()
        for (a in actors) {
            a.active = false
            a.kiteFlying = false
            a.accessory = SeasonAccessory.NONE
            a.locomotion = SeasonLocomotion.IDLE
            a.phase = randomizer.nextFloat(0f, 6.28f)
        }
        cartActive = false
        fishCatchProgress = 0f
        fishCaughtCount = 0
        nextFishTimer = 4.2f
        ballInFlight = false

        when (activity) {
            SummerActivity.KITE_FLYING -> {
                val primaryKites = longArrayOf(0xFFEF5350L, 0xFF42A5F5L, 0xFFFFA726L, 0xFFAB47BCL)
                val secondaryKites = longArrayOf(0xFFFFEE58L, 0xFF66BB6AL, 0xFFEC407AL, 0xFF26C6DAL)
                val targets = floatArrayOf(0.24f, 0.50f, 0.74f)
                val shift = randomizer.nextFloat(-0.04f, 0.04f)
                for (i in 0 until 3) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.SUMMER, i, usedSigs)
                    a.startX = if (i < 2) -0.10f - i * 0.09f else 1.12f
                    a.x = a.startX
                    a.targetX = (targets[i] + shift).coerceIn(0.16f, 0.84f)
                    a.y = 0.78f + (i % 2) * 0.03f
                    a.targetY = a.y
                    a.facingRight = a.targetX > a.startX
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.KITE_SPOOL
                    a.kiteColorPrimary = primaryKites[(i + randomizer.nextInt(primaryKites.size)) % primaryKites.size]
                    a.kiteColorSecondary = secondaryKites[(i + randomizer.nextInt(secondaryKites.size)) % secondaryKites.size]
                    a.kiteX = a.x
                    a.kiteY = a.y - 0.08f
                    a.kiteFlying = false
                }
            }

            SummerActivity.ICE_CREAM_SELLER -> {
                cartActive = true
                val fromLeft = randomizer.nextFloat() > 0.35f
                cartFacingRight = fromLeft
                cartX = if (fromLeft) -0.16f else 1.16f
                cartY = 0.80f

                // Vendor
                val vendor = actors[0]
                vendor.active = true
                vendor.appearance = randomizer.nextAppearance(SeasonId.SUMMER, 0, usedSigs)
                vendor.x = cartX + (if (fromLeft) -0.075f else 0.075f)
                vendor.y = cartY
                vendor.targetX = 0.44f
                vendor.facingRight = fromLeft
                vendor.locomotion = SeasonLocomotion.WALKING
                vendor.accessory = SeasonAccessory.SUN_HAT

                // 2 kids coming to buy cones
                for (i in 1..2) {
                    val kid = actors[i]
                    kid.active = true
                    kid.appearance = randomizer.nextAppearance(SeasonId.SUMMER, i, usedSigs)
                    kid.appearance = kid.appearance.copy(heightScale = kid.appearance.heightScale * 0.86f)
                    kid.startX = if (i == 1) 1.14f else 1.26f
                    kid.x = kid.startX
                    kid.targetX = 0.56f + (i - 1) * 0.11f
                    kid.y = 0.81f + (i - 1) * 0.02f
                    kid.facingRight = false
                    kid.locomotion = SeasonLocomotion.RUNNING
                    kid.accessory = SeasonAccessory.NONE
                }
            }

            SummerActivity.POOL_SWIMMING -> {
                // 3 swimmers in the turquoise swimming pool region (x: 0.16..0.52, y: 0.68..0.82)
                for (i in 0 until 3) {
                    val s = actors[i]
                    s.active = true
                    s.appearance = randomizer.nextAppearance(SeasonId.SUMMER, i, usedSigs)
                    s.x = 0.20f + i * 0.11f
                    s.y = 0.70f + i * 0.055f
                    s.targetX = if (i % 2 == 0) 0.49f else 0.19f
                    s.facingRight = i % 2 == 0
                    s.locomotion = SeasonLocomotion.SWIMMING
                    s.accessory = SeasonAccessory.NONE
                }
            }

            SummerActivity.LAKE_FISHING -> {
                val fisher = actors[0]
                fisher.active = true
                fisher.appearance = randomizer.nextAppearance(SeasonId.SUMMER, 0, usedSigs)
                fisher.startX = -0.10f
                fisher.x = fisher.startX
                fisher.targetX = 0.58f
                fisher.y = 0.77f
                fisher.facingRight = true
                fisher.locomotion = SeasonLocomotion.WALKING
                fisher.accessory = SeasonAccessory.SUN_HAT
                fishBobberX = 0.77f
                fishBobberY = 0.82f
            }

            SummerActivity.FOOTBALL_MATCH -> {
                val teamAColor = 0xFFE53935L
                val teamBColor = 0xFF1E88E5L
                val startXs = floatArrayOf(-0.10f, -0.22f, 1.10f, 1.22f)
                val targetXs = floatArrayOf(0.28f, 0.44f, 0.58f, 0.74f)
                val ys = floatArrayOf(0.76f, 0.83f, 0.77f, 0.82f)
                for (i in 0 until 4) {
                    val p = actors[i]
                    p.active = true
                    p.teamId = if (i < 2) 0 else 1
                    val baseApp = randomizer.nextAppearance(SeasonId.SUMMER, i, usedSigs)
                    p.appearance = baseApp.copy(
                        shirtColor = if (p.teamId == 0) teamAColor else teamBColor,
                        bottomColor = 0xFFF5F5F5L
                    )
                    p.startX = startXs[i]
                    p.x = p.startX
                    p.targetX = targetXs[i]
                    p.y = ys[i]
                    p.facingRight = i < 2
                    p.locomotion = SeasonLocomotion.RUNNING
                    p.accessory = SeasonAccessory.NONE
                }
                ballX = 0.50f
                ballY = 0.81f
                ballOwnerSlot = 1
                ballPassTimer = 2.0f
            }
        }
    }

    fun startNextActivity() {
        startActivity(bag.next())
    }

    fun update(rawDtSec: Float) {
        val dt = rawDtSec.coerceIn(0f, 0.1f)
        worldTimeSec += dt
        activityElapsedSec += dt

        // Update ambient world elements
        for (c in clouds) {
            c.x += c.speed * dt
            if (c.x > 1.22f) c.x = -0.22f
        }
        for (b in butterflies) {
            b.phase += dt * 7.5f
            b.x += b.speed * dt
            b.y = b.baseY + sin(b.phase * 0.25f) * 0.045f
            if (b.x > 1.08f) b.x = -0.08f
        }
        for (bird in birds) {
            bird.phase += dt * 6.0f
            bird.x += bird.speed * dt
            if (bird.x > 1.15f) {
                bird.x = -0.15f
                bird.y = 0.11f + randomizer.nextFloat() * 0.14f
            }
        }

        val exitStart = (activityDurationSec - 4.8f).coerceAtLeast(activityDurationSec * 0.72f)
        val isExiting = activityElapsedSec >= exitStart

        when (currentActivity) {
            SummerActivity.KITE_FLYING -> updateKites(dt, isExiting)
            SummerActivity.ICE_CREAM_SELLER -> updateIceCream(dt, isExiting)
            SummerActivity.POOL_SWIMMING -> updateSwimming(dt, isExiting)
            SummerActivity.LAKE_FISHING -> updateFishing(dt, isExiting)
            SummerActivity.FOOTBALL_MATCH -> updateFootball(dt, isExiting)
        }

        if (activityElapsedSec >= activityDurationSec) {
            completedActivityCount++
            startNextActivity()
        }
    }

    private fun updateKites(dt: Float, isExiting: Boolean) {
        for (i in 0 until 3) {
            val a = actors[i]
            if (!a.active) continue
            if (!isExiting) {
                val dx = a.targetX - a.x
                if (abs(dx) > 0.012f) {
                    val step = (0.14f * dt).coerceAtMost(abs(dx))
                    a.x += if (dx > 0f) step else -step
                    a.facingRight = dx > 0f
                    a.locomotion = SeasonLocomotion.WALKING
                    a.phase += dt * 6.2f
                    a.kiteFlying = false
                    a.kiteX = a.x + (if (a.facingRight) 0.03f else -0.03f)
                    a.kiteY = a.y - 0.10f
                } else {
                    a.locomotion = SeasonLocomotion.IDLE
                    a.facingRight = i != 2
                    a.phase += dt * 2.1f
                    a.kiteFlying = true
                    val windX = sin(worldTimeSec * 0.9f + i * 1.4f) * 0.07f + 0.06f
                    val desiredKX = (a.x + windX).coerceIn(0.10f, 0.90f)
                    val desiredKY = (0.22f + (i % 2) * 0.08f + cos(worldTimeSec * 1.1f + i) * 0.035f)
                    a.kiteX += (desiredKX - a.kiteX) * (dt * 2.2f).coerceAtMost(1f)
                    a.kiteY += (desiredKY - a.kiteY) * (dt * 2.2f).coerceAtMost(1f)
                }
            } else {
                // Reel kite down smoothly, then run off-screen
                val nearHandY = a.y - 0.10f
                if (a.kiteY < nearHandY - 0.04f) {
                    a.kiteX += (a.x - a.kiteX) * (dt * 3.0f).coerceAtMost(1f)
                    a.kiteY += (nearHandY - a.kiteY) * (dt * 2.6f).coerceAtMost(1f)
                    a.phase += dt * 2.8f
                } else {
                    a.kiteFlying = false
                    val exitDir = if (i < 2) -1f else 1f
                    a.x += exitDir * 0.24f * dt
                    a.facingRight = exitDir > 0f
                    a.locomotion = SeasonLocomotion.RUNNING
                    a.phase += dt * 10.5f
                    a.kiteX = a.x + exitDir * 0.03f
                    a.kiteY = a.y - 0.10f
                }
            }
        }
    }

    private fun updateIceCream(dt: Float, isExiting: Boolean) {
        val vendor = actors[0]
        val stopCartX = 0.44f
        if (!isExiting) {
            val dx = stopCartX - cartX
            if (abs(dx) > 0.01f) {
                val step = (0.14f * dt).coerceAtMost(abs(dx))
                cartX += if (dx > 0f) step else -step
                cartWheelPhase += dt * 6.0f
                vendor.locomotion = SeasonLocomotion.WALKING
                vendor.phase += dt * 6.2f
            } else {
                vendor.locomotion = SeasonLocomotion.IDLE
                vendor.phase += dt * 2.2f
            }
            vendor.x = cartX + (if (cartFacingRight) -0.075f else 0.075f)
            vendor.facingRight = cartFacingRight

            // Kids approach cart, receive cone, linger happy
            for (i in 1..2) {
                val kid = actors[i]
                val kdx = kid.targetX - kid.x
                if (abs(kdx) > 0.012f) {
                    val kStep = (0.20f * dt).coerceAtMost(abs(kdx))
                    kid.x += if (kdx > 0f) kStep else -kStep
                    kid.facingRight = kdx > 0f
                    kid.locomotion = SeasonLocomotion.RUNNING
                    kid.phase += dt * 9.5f
                } else {
                    kid.locomotion = SeasonLocomotion.IDLE
                    kid.facingRight = false
                    kid.phase += dt * 2.4f
                    if (abs(cartX - stopCartX) < 0.03f) {
                        kid.accessory = SeasonAccessory.ICE_CREAM_CONE
                    }
                }
            }
        } else {
            val dir = if (cartFacingRight) 1f else -1f
            cartX += dir * 0.20f * dt
            cartWheelPhase += dt * 8.5f
            vendor.x = cartX - dir * 0.075f
            vendor.locomotion = SeasonLocomotion.WALKING
            vendor.phase += dt * 7.5f
            for (i in 1..2) {
                val kid = actors[i]
                kid.x += 0.22f * dt
                kid.facingRight = true
                kid.locomotion = SeasonLocomotion.WALKING
                kid.phase += dt * 7.5f
            }
        }
    }

    private fun updateSwimming(dt: Float, isExiting: Boolean) {
        for (i in 0 until 3) {
            val s = actors[i]
            if (!s.active) continue
            s.phase += dt * 3.8f
            val speed = 0.068f + (i % 2) * 0.016f
            if (!isExiting) {
                val minX = 0.19f
                val maxX = 0.50f
                s.x += (if (s.facingRight) speed else -speed) * dt
                if (s.x >= maxX) {
                    s.x = maxX
                    s.facingRight = false
                } else if (s.x <= minX) {
                    s.x = minX
                    s.facingRight = true
                }
            } else {
                // Gently glide to pool edge near exit
                val dx = 0.20f - s.x
                if (abs(dx) > 0.015f) {
                    s.x += (if (dx > 0f) speed else -speed) * dt
                    s.facingRight = dx > 0f
                }
            }
        }
    }

    private fun updateFishing(dt: Float, isExiting: Boolean) {
        val fisher = actors[0]
        if (!isExiting) {
            val dx = fisher.targetX - fisher.x
            if (abs(dx) > 0.012f) {
                val step = (0.14f * dt).coerceAtMost(abs(dx))
                fisher.x += if (dx > 0f) step else -step
                fisher.facingRight = dx > 0f
                fisher.locomotion = SeasonLocomotion.WALKING
                fisher.phase += dt * 6.0f
            } else {
                fisher.locomotion = SeasonLocomotion.SITTING
                fisher.facingRight = true
                fisher.phase += dt * 2.0f
                if (fishCatchProgress > 0f) {
                    fishCatchProgress += dt * 0.72f
                    if (fishCatchProgress >= 1f) {
                        fishCatchProgress = 0f
                        fishCaughtCount++
                        nextFishTimer = 5.0f + randomizer.nextFloat() * 3.5f
                    }
                } else {
                    nextFishTimer -= dt
                    if (nextFishTimer <= 0f) {
                        fishCatchProgress = 0.01f
                    }
                }
            }
        } else {
            fishCatchProgress = 0f
            fisher.locomotion = SeasonLocomotion.WALKING
            fisher.facingRight = false
            fisher.x -= 0.20f * dt
            fisher.phase += dt * 7.5f
        }
    }

    private fun updateFootball(dt: Float, isExiting: Boolean) {
        if (!isExiting) {
            val allArrived = actors.all { abs(it.x - it.targetX) < 0.03f || !it.active }
            for (i in 0 until 4) {
                val p = actors[i]
                val dx = p.targetX - p.x
                if (!allArrived && abs(dx) > 0.015f) {
                    val step = (0.24f * dt).coerceAtMost(abs(dx))
                    p.x += if (dx > 0f) step else -step
                    p.facingRight = dx > 0f
                    p.locomotion = SeasonLocomotion.RUNNING
                    p.phase += dt * 10.5f
                } else {
                    val sway = sin(worldTimeSec * 1.4f + i * 1.9f) * 0.045f
                    val desired = (p.targetX + sway).coerceIn(0.14f, 0.86f)
                    val moveDx = desired - p.x
                    p.x += moveDx * (dt * 2.5f).coerceAtMost(1f)
                    p.facingRight = ballX >= p.x
                    p.locomotion = if (abs(moveDx) > 0.008f) SeasonLocomotion.RUNNING else SeasonLocomotion.IDLE
                    p.phase += dt * (if (p.locomotion == SeasonLocomotion.RUNNING) 9.2f else 2.2f)
                }
            }

            if (allArrived) {
                if (ballInFlight) {
                    ballFlightProgress += dt * 1.45f
                    ballSpin += dt * 12f
                    val t = ballFlightProgress.coerceIn(0f, 1f)
                    ballX = ballFromX + (ballToX - ballFromX) * t
                    ballY = 0.82f - sin(t * PI.toFloat()) * 0.14f
                    if (t >= 1f) {
                        ballInFlight = false
                        ballPassTimer = 1.4f + randomizer.nextFloat() * 1.2f
                    }
                } else {
                    val owner = actors[ballOwnerSlot]
                    ballX = owner.x + (if (owner.facingRight) 0.025f else -0.025f)
                    ballY = owner.y + 0.008f
                    ballSpin += dt * 3f
                    ballPassTimer -= dt
                    if (ballPassTimer <= 0f) {
                        var nextOwner = randomizer.nextInt(4)
                        if (nextOwner == ballOwnerSlot) nextOwner = (ballOwnerSlot + 1) % 4
                        ballFromX = ballX
                        ballToX = actors[nextOwner].x
                        ballOwnerSlot = nextOwner
                        ballFlightProgress = 0f
                        ballInFlight = true
                    }
                }
            }
        } else {
            for (i in 0 until 4) {
                val p = actors[i]
                val dir = if (i < 2) -1f else 1f
                p.x += dir * 0.24f * dt
                p.facingRight = dir > 0f
                p.locomotion = SeasonLocomotion.RUNNING
                p.phase += dt * 10.5f
            }
        }
    }
}
