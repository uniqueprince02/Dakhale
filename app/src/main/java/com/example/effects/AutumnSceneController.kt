package com.example.effects

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class AutumnActivity(val defaultDurationSec: Float, val label: String) {
    LEAF_PILE_JUMP(36f, "Leaf Pile Jump"),
    SCARF_STROLL(40f, "Scarf Stroll"),
    LEAF_RAKING(44f, "Leaf Raking"),
    PARK_BENCH_TEA(42f, "Park Bench Tea")
}

class AutumnActor(val slot: Int) {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0.80f
    var targetX: Float = 0.5f
    var facingRight: Boolean = true
    var phase: Float = 0f
    var locomotion: SeasonLocomotion = SeasonLocomotion.IDLE
    var accessory: SeasonAccessory = SeasonAccessory.SCARF
    var jumpOffset: Float = 0f
    var jumpPhase: Float = 0f
    var appearance: SeasonCharacterAppearance = SeasonAppearanceRandomizer(3L).nextAppearance(SeasonId.AUTUMN, slot)
}

class AutumnFallingLeaf(
    var x: Float,
    var y: Float,
    var fallSpeed: Float,
    var swayAmp: Float,
    var swayPhase: Float,
    var rotationDeg: Float,
    var rotSpeed: Float,
    var sizePxScale: Float,
    var colorArgb: Long
)

class AutumnCloud(var x: Float, var y: Float, var widthFrac: Float, var speed: Float)

/**
 * Pure Kotlin zero-GC simulation controller for the Autumn Home card world.
 * Features tumbling maple/oak leaves in warm wind and 4 cozy autumn activities.
 */
class AutumnSceneController(
    seed: Long = System.nanoTime(),
    private val activityDurationsSec: Map<AutumnActivity, Float> = emptyMap(),
    var durationScale: Float = 1.0f
) {
    private val rng = Random(seed)
    private val randomizer = SeasonAppearanceRandomizer(seed xor 0x6a09e667f3bcc908L)
    private val bag = ShuffledActivityBag(AutumnActivity.entries, rng)

    private val leafPalette = longArrayOf(
        0xFFE65100L, 0xFFEF6C00L, 0xFFF9A825L, 0xFFC62828L, 0xFFD84315L, 0xFFFFB300L
    )

    val actors = Array(3) { AutumnActor(it) }
    val clouds = Array(2) { i ->
        AutumnCloud(x = 0.22f + i * 0.45f, y = 0.14f + i * 0.06f, widthFrac = 0.18f, speed = 0.01f + i * 0.004f)
    }
    val leaves = Array(38) {
        AutumnFallingLeaf(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            fallSpeed = 0.07f + rng.nextFloat() * 0.08f,
            swayAmp = 0.018f + rng.nextFloat() * 0.03f,
            swayPhase = rng.nextFloat() * 6.28f,
            rotationDeg = rng.nextFloat() * 360f,
            rotSpeed = (rng.nextFloat() - 0.5f) * 90f,
            sizePxScale = 0.7f + rng.nextFloat() * 0.65f,
            colorArgb = leafPalette[rng.nextInt(leafPalette.size)]
        )
    }

    var currentActivity: AutumnActivity = AutumnActivity.LEAF_PILE_JUMP
        private set
    var activityElapsedSec: Float = 0f
        private set
    var activityDurationSec: Float = 36f
        private set
    var worldTimeSec: Float = 0f
        private set
    var leafPileSize: Float = 1.0f
        private set
    var windShift: Float = 0.35f
        private set
    var completedActivityCount: Int = 0
        private set

    init {
        startNextActivity()
    }

    fun startActivity(activity: AutumnActivity) {
        currentActivity = activity
        activityElapsedSec = 0f
        val base = activityDurationsSec[activity] ?: activity.defaultDurationSec
        activityDurationSec = (base * durationScale).coerceAtLeast(8f)
        leafPileSize = if (activity == AutumnActivity.LEAF_RAKING) 0.45f else 1.0f

        val usedSigs = mutableSetOf<Int>()
        for (a in actors) {
            a.active = false
            a.jumpOffset = 0f
            a.jumpPhase = 0f
            a.accessory = SeasonAccessory.SCARF
            a.locomotion = SeasonLocomotion.IDLE
            a.phase = randomizer.nextFloat(0f, 6.28f)
        }

        when (activity) {
            AutumnActivity.LEAF_PILE_JUMP -> {
                val targetXs = floatArrayOf(0.32f, 0.52f, 0.70f)
                for (i in 0 until 3) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.AUTUMN, i, usedSigs)
                    a.x = if (i < 2) -0.10f - i * 0.12f else 1.12f
                    a.targetX = targetXs[i]
                    a.y = 0.80f + (i % 2) * 0.02f
                    a.facingRight = i < 2
                    a.locomotion = SeasonLocomotion.RUNNING
                    a.accessory = SeasonAccessory.SCARF
                    a.jumpPhase = i * 1.9f
                }
            }

            AutumnActivity.SCARF_STROLL -> {
                for (i in 0 until 3) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.AUTUMN, i, usedSigs)
                    val fromLeft = i != 1
                    a.facingRight = fromLeft
                    a.x = if (fromLeft) -0.12f - i * 0.18f else 1.15f
                    a.y = 0.79f + (i % 2) * 0.04f
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.SCARF
                }
            }

            AutumnActivity.LEAF_RAKING -> {
                for (i in 0 until 2) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.AUTUMN, i, usedSigs)
                    a.x = if (i == 0) -0.12f else 1.12f
                    a.targetX = if (i == 0) 0.36f else 0.64f
                    a.y = 0.80f
                    a.facingRight = i == 0
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.RAKE
                }
            }

            AutumnActivity.PARK_BENCH_TEA -> {
                for (i in 0 until 2) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.AUTUMN, i, usedSigs)
                    a.x = if (i == 0) -0.12f else 1.12f
                    a.targetX = if (i == 0) 0.44f else 0.56f
                    a.y = 0.78f
                    a.facingRight = i == 0
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.TEA_MUG
                }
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
        windShift = 0.28f + 0.25f * sin(worldTimeSec * 0.65f)

        for (c in clouds) {
            c.x += c.speed * dt
            if (c.x > 1.22f) c.x = -0.22f
        }
        for (leaf in leaves) {
            leaf.swayPhase += dt * 1.8f
            leaf.y += leaf.fallSpeed * dt
            leaf.x += (sin(leaf.swayPhase) * leaf.swayAmp + windShift * 0.06f) * dt
            leaf.rotationDeg += leaf.rotSpeed * dt
            if (leaf.y > 0.96f || leaf.x > 1.08f) {
                leaf.y = -0.06f
                leaf.x = rng.nextFloat() * 1.05f - 0.12f
            }
        }

        val exitStart = (activityDurationSec - 4.4f).coerceAtLeast(activityDurationSec * 0.72f)
        val isExiting = activityElapsedSec >= exitStart

        when (currentActivity) {
            AutumnActivity.LEAF_PILE_JUMP -> {
                for (i in 0 until 3) {
                    val a = actors[i]
                    if (!isExiting) {
                        val dx = a.targetX - a.x
                        if (abs(dx) > 0.015f) {
                            a.x += (if (dx > 0f) 0.20f else -0.20f) * dt
                            a.facingRight = dx > 0f
                            a.locomotion = SeasonLocomotion.RUNNING
                            a.phase += dt * 9.5f
                        } else {
                            a.jumpPhase += dt * 3.8f
                            val s = sin(a.jumpPhase)
                            if (s > 0f) {
                                a.locomotion = SeasonLocomotion.JUMPING
                                a.jumpOffset = s * 0.09f
                            } else {
                                a.locomotion = SeasonLocomotion.IDLE
                                a.jumpOffset = 0f
                            }
                            a.phase += dt * 2.5f
                        }
                    } else {
                        a.jumpOffset = 0f
                        val dir = if (i < 2) -1f else 1f
                        a.x += dir * 0.22f * dt
                        a.facingRight = dir > 0f
                        a.locomotion = SeasonLocomotion.RUNNING
                        a.phase += dt * 9.8f
                    }
                }
            }

            AutumnActivity.SCARF_STROLL -> {
                for (i in 0 until 3) {
                    val a = actors[i]
                    val speed = 0.085f + (i % 2) * 0.015f
                    a.x += (if (a.facingRight) speed else -speed) * dt
                    a.phase += dt * 5.4f
                    if (a.facingRight && a.x > 1.16f) a.x = -0.14f
                    if (!a.facingRight && a.x < -0.16f) a.x = 1.14f
                }
            }

            AutumnActivity.LEAF_RAKING -> {
                leafPileSize = (leafPileSize + dt * 0.025f).coerceAtMost(1.35f)
                for (i in 0 until 2) {
                    val a = actors[i]
                    if (!isExiting) {
                        val dx = a.targetX - a.x
                        if (abs(dx) > 0.014f) {
                            a.x += (if (dx > 0f) 0.13f else -0.13f) * dt
                            a.facingRight = dx > 0f
                            a.locomotion = SeasonLocomotion.WALKING
                            a.phase += dt * 5.8f
                        } else {
                            a.facingRight = i == 0
                            a.locomotion = SeasonLocomotion.IDLE
                            a.phase += dt * 2.8f
                        }
                    } else {
                        val dir = if (i == 0) -1f else 1f
                        a.x += dir * 0.18f * dt
                        a.facingRight = dir > 0f
                        a.locomotion = SeasonLocomotion.WALKING
                        a.phase += dt * 6.8f
                    }
                }
            }

            AutumnActivity.PARK_BENCH_TEA -> {
                for (i in 0 until 2) {
                    val a = actors[i]
                    if (!isExiting) {
                        val dx = a.targetX - a.x
                        if (abs(dx) > 0.014f) {
                            a.x += (if (dx > 0f) 0.13f else -0.13f) * dt
                            a.facingRight = dx > 0f
                            a.locomotion = SeasonLocomotion.WALKING
                            a.phase += dt * 5.6f
                        } else {
                            a.locomotion = SeasonLocomotion.SITTING
                            a.facingRight = i == 0
                            a.phase += dt * 2.2f
                        }
                    } else {
                        val dir = if (i == 0) -1f else 1f
                        a.x += dir * 0.18f * dt
                        a.facingRight = dir > 0f
                        a.locomotion = SeasonLocomotion.WALKING
                        a.phase += dt * 6.8f
                    }
                }
            }
        }

        if (activityElapsedSec >= activityDurationSec) {
            completedActivityCount++
            startNextActivity()
        }
    }
}
