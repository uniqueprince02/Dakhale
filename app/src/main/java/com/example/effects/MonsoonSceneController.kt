package com.example.effects

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class MonsoonActivity(val defaultDurationSec: Float, val label: String) {
    UMBRELLA_WALK(36f, "Umbrella Walk"),
    PUDDLE_JUMPING(34f, "Puddle Jumping"),
    PAPER_BOAT_RACE(46f, "Paper Boat Race"),
    RAINCOAT_FISHING(52f, "Raincoat Fishing"),
    BICYCLE_RIDE(38f, "Bicycle Ride"),
    FROGS_BY_WATER(34f, "Frogs by Water")
}

class MonsoonActor(val slot: Int) {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0.80f
    var targetX: Float = 0.5f
    var facingRight: Boolean = true
    var phase: Float = 0f
    var locomotion: SeasonLocomotion = SeasonLocomotion.IDLE
    var accessory: SeasonAccessory = SeasonAccessory.NONE
    var jumpOffset: Float = 0f
    var jumpPhase: Float = 0f
    var appearance: SeasonCharacterAppearance = SeasonAppearanceRandomizer(2L).nextAppearance(SeasonId.MONSOON, slot)
}

class MonsoonRaindrop(
    var x: Float,
    var y: Float,
    var speed: Float,
    var length: Float,
    var depth: Float
)

class MonsoonRipple(
    var active: Boolean = false,
    var x: Float = 0.5f,
    var y: Float = 0.82f,
    var radius: Float = 0f,
    var maxRadius: Float = 0.04f,
    var alpha: Float = 0f
)

class MonsoonSplash(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.45f
)

class MonsoonPaperBoat(
    var active: Boolean = false,
    var x: Float = 0.2f,
    var y: Float = 0.82f,
    var speed: Float = 0.05f,
    var colorArgb: Long = 0xFFFFFFFFL,
    var phase: Float = 0f
)

class MonsoonFrog(
    var active: Boolean = false,
    var x: Float = 0.2f,
    var y: Float = 0.84f,
    var facingRight: Boolean = true,
    var hopOffset: Float = 0f,
    var hopTimer: Float = 1.5f,
    var croakPulse: Float = 0f,
    var phase: Float = 0f
)

/**
 * Pure Kotlin zero-GC simulation controller for the Monsoon Home card world.
 * Includes animated rain, wind gusts, lightning flashes, puddle ripples/splashes,
 * and all 6 monsoon activities in shuffled non-repeating order.
 */
class MonsoonSceneController(
    seed: Long = System.nanoTime(),
    private val activityDurationsSec: Map<MonsoonActivity, Float> = emptyMap(),
    var durationScale: Float = 1.0f
) {
    private val rng = Random(seed)
    private val randomizer = SeasonAppearanceRandomizer(seed xor 0x3b9a8f12c4e57d01L)
    private val bag = ShuffledActivityBag(MonsoonActivity.entries, rng)

    val actors = Array(4) { MonsoonActor(it) }
    val boats = Array(3) { MonsoonPaperBoat() }
    val frogs = Array(4) { MonsoonFrog() }

    val raindrops = Array(64) {
        val d = 0.45f + rng.nextFloat() * 0.55f
        MonsoonRaindrop(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            speed = 0.9f + d * 1.15f,
            length = 0.03f + d * 0.045f,
            depth = d
        )
    }
    val ripples = Array(14) { MonsoonRipple() }
    val splashes = Array(28) { MonsoonSplash() }

    var currentActivity: MonsoonActivity = MonsoonActivity.UMBRELLA_WALK
        private set
    var activityElapsedSec: Float = 0f
        private set
    var activityDurationSec: Float = 36f
        private set
    var worldTimeSec: Float = 0f
        private set

    // Weather dynamics
    var windStrength: Float = 0.45f
        private set
    var cloudOffset: Float = 0f
        private set
    var lightningAlpha: Float = 0f
        private set
    var lightningX: Float = 0.62f
        private set
    var thunderPulse: Float = 0f
        private set
    private var nextLightningSec: Float = 7.5f
    private var rippleSpawnTimer: Float = 0f

    // Fishing state
    var fishBobberX: Float = 0.76f
    var fishBobberY: Float = 0.84f
    var fishCatchProgress: Float = 0f
    var fishCaughtCount: Int = 0
    private var nextFishTimer: Float = 4.6f

    var completedActivityCount: Int = 0
        private set

    init {
        startNextActivity()
    }

    fun startActivity(activity: MonsoonActivity) {
        currentActivity = activity
        activityElapsedSec = 0f
        val base = activityDurationsSec[activity] ?: activity.defaultDurationSec
        activityDurationSec = (base * durationScale).coerceAtLeast(8f)

        val usedSigs = mutableSetOf<Int>()
        for (a in actors) {
            a.active = false
            a.jumpOffset = 0f
            a.jumpPhase = 0f
            a.accessory = SeasonAccessory.NONE
            a.locomotion = SeasonLocomotion.IDLE
            a.phase = randomizer.nextFloat(0f, 6.28f)
        }
        for (b in boats) b.active = false
        for (f in frogs) f.active = false
        fishCatchProgress = 0f
        fishCaughtCount = 0
        nextFishTimer = 4.2f

        when (activity) {
            MonsoonActivity.UMBRELLA_WALK -> {
                for (i in 0 until 4) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.MONSOON, i, usedSigs)
                    val fromLeft = i % 2 == 0
                    a.facingRight = fromLeft
                    a.x = if (fromLeft) -0.12f - i * 0.16f else 1.12f + i * 0.14f
                    a.targetX = if (fromLeft) 1.18f else -0.18f
                    a.y = 0.78f + (i % 2) * 0.045f
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.UMBRELLA
                }
            }

            MonsoonActivity.PUDDLE_JUMPING -> {
                val puddleXs = floatArrayOf(0.28f, 0.52f, 0.74f)
                for (i in 0 until 3) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.MONSOON, i, usedSigs)
                    a.appearance = a.appearance.copy(heightScale = a.appearance.heightScale * 0.88f)
                    a.x = if (i < 2) -0.10f - i * 0.12f else 1.14f
                    a.targetX = puddleXs[i]
                    a.y = 0.81f + (i % 2) * 0.02f
                    a.facingRight = i < 2
                    a.locomotion = SeasonLocomotion.RUNNING
                    a.accessory = SeasonAccessory.RAINCOAT
                    a.jumpPhase = i * 1.6f
                }
            }

            MonsoonActivity.PAPER_BOAT_RACE -> {
                val boatColors = longArrayOf(0xFFFFFFFFL, 0xFFFFF59DL, 0xFF81D4FAL, 0xFFF48FB1L)
                for (i in 0 until 3) {
                    val a = actors[i]
                    a.active = true
                    a.appearance = randomizer.nextAppearance(SeasonId.MONSOON, i, usedSigs)
                    a.x = -0.10f - i * 0.12f
                    a.targetX = 0.18f + i * 0.14f
                    a.y = 0.75f + (i % 2) * 0.015f
                    a.facingRight = true
                    a.locomotion = SeasonLocomotion.WALKING
                    a.accessory = SeasonAccessory.RAINCOAT

                    val boat = boats[i]
                    boat.active = false
                    boat.x = a.targetX + 0.05f
                    boat.y = 0.84f + (i - 1) * 0.025f
                    boat.speed = 0.042f + randomizer.nextFloat() * 0.045f
                    boat.colorArgb = boatColors[(i + randomizer.nextInt(boatColors.size)) % boatColors.size]
                    boat.phase = i * 1.2f
                }
            }

            MonsoonActivity.RAINCOAT_FISHING -> {
                val fisher = actors[0]
                fisher.active = true
                val baseApp = randomizer.nextAppearance(SeasonId.MONSOON, 0, usedSigs)
                fisher.appearance = baseApp.copy(shirtColor = 0xFFFDD835L) // bright raincoat yellow
                fisher.x = -0.10f
                fisher.targetX = 0.56f
                fisher.y = 0.76f
                fisher.facingRight = true
                fisher.locomotion = SeasonLocomotion.WALKING
                fisher.accessory = SeasonAccessory.RAINCOAT
                fishBobberX = 0.77f
                fishBobberY = 0.84f
            }

            MonsoonActivity.BICYCLE_RIDE -> {
                for (i in 0 until 2) {
                    val c = actors[i]
                    c.active = true
                    c.appearance = randomizer.nextAppearance(SeasonId.MONSOON, i, usedSigs)
                    val fromLeft = i == 0
                    c.facingRight = fromLeft
                    c.x = if (fromLeft) -0.14f else 1.20f
                    c.targetX = if (fromLeft) 1.22f else -0.20f
                    c.y = 0.80f + i * 0.045f
                    c.locomotion = SeasonLocomotion.CYCLING
                    c.accessory = SeasonAccessory.NONE
                }
            }

            MonsoonActivity.FROGS_BY_WATER -> {
                val startPositions = floatArrayOf(0.18f, 0.38f, 0.62f, 0.82f)
                for (i in 0 until 4) {
                    val f = frogs[i]
                    f.active = true
                    f.x = startPositions[i]
                    f.y = 0.82f + (i % 2) * 0.04f
                    f.facingRight = i % 2 == 0
                    f.hopOffset = 0f
                    f.hopTimer = 0.6f + i * 0.7f
                    f.croakPulse = 0f
                    f.phase = i * 1.1f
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

        // Wind gusts & clouds
        windStrength = 0.42f + 0.32f * sin(worldTimeSec * 0.55f)
        cloudOffset += (0.015f + windStrength * 0.02f) * dt
        if (cloudOffset > 1f) cloudOffset -= 1f

        // Occasional atmospheric lightning & thunder pulse (never strobing)
        if (lightningAlpha > 0f) {
            lightningAlpha = (lightningAlpha - dt * 2.4f).coerceAtLeast(0f)
        }
        if (thunderPulse > 0f) {
            thunderPulse = (thunderPulse - dt * 0.9f).coerceAtLeast(0f)
        }
        nextLightningSec -= dt
        if (nextLightningSec <= 0f) {
            lightningAlpha = 0.92f
            thunderPulse = 1.0f
            lightningX = 0.18f + randomizer.nextFloat() * 0.64f
            nextLightningSec = 8.5f + randomizer.nextFloat() * 8.0f
        }

        // Update rain streaks
        for (drop in raindrops) {
            drop.y += drop.speed * dt
            drop.x += (windStrength * 0.42f) * drop.speed * dt
            if (drop.y > 1.05f || drop.x > 1.12f) {
                drop.y = -0.08f
                drop.x = rng.nextFloat() * 1.1f - 0.18f
            }
        }

        // Spawn gentle rain ripples in puddles/stream
        rippleSpawnTimer -= dt
        if (rippleSpawnTimer <= 0f) {
            spawnRipple(0.10f + rng.nextFloat() * 0.80f, 0.80f + rng.nextFloat() * 0.12f, 0.03f + rng.nextFloat() * 0.025f)
            rippleSpawnTimer = 0.22f
        }
        for (r in ripples) {
            if (!r.active) continue
            r.radius += dt * 0.055f
            r.alpha = (1f - r.radius / r.maxRadius).coerceIn(0f, 1f) * 0.65f
            if (r.radius >= r.maxRadius) r.active = false
        }
        for (s in splashes) {
            if (!s.active) continue
            s.life += dt
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.vy += 0.95f * dt // gravity
            if (s.life >= s.maxLife) s.active = false
        }

        val exitStart = (activityDurationSec - 4.5f).coerceAtLeast(activityDurationSec * 0.72f)
        val isExiting = activityElapsedSec >= exitStart

        when (currentActivity) {
            MonsoonActivity.UMBRELLA_WALK -> updateUmbrellaWalk(dt)
            MonsoonActivity.PUDDLE_JUMPING -> updatePuddleJumping(dt, isExiting)
            MonsoonActivity.PAPER_BOAT_RACE -> updatePaperBoats(dt, isExiting)
            MonsoonActivity.RAINCOAT_FISHING -> updateRaincoatFishing(dt, isExiting)
            MonsoonActivity.BICYCLE_RIDE -> updateBicycleRide(dt)
            MonsoonActivity.FROGS_BY_WATER -> updateFrogs(dt)
        }

        if (activityElapsedSec >= activityDurationSec) {
            completedActivityCount++
            startNextActivity()
        }
    }

    fun spawnRipple(x: Float, y: Float, maxRadius: Float = 0.045f) {
        val slot = ripples.firstOrNull { !it.active } ?: return
        slot.active = true
        slot.x = x
        slot.y = y
        slot.radius = 0.005f
        slot.maxRadius = maxRadius
        slot.alpha = 0.75f
    }

    fun spawnSplash(x: Float, y: Float, count: Int = 6) {
        var spawned = 0
        for (s in splashes) {
            if (s.active) continue
            s.active = true
            s.x = x
            s.y = y
            s.vx = (rng.nextFloat() - 0.5f) * 0.24f
            s.vy = -(0.18f + rng.nextFloat() * 0.22f)
            s.life = 0f
            s.maxLife = 0.35f + rng.nextFloat() * 0.22f
            spawned++
            if (spawned >= count) break
        }
    }

    private fun updateUmbrellaWalk(dt: Float) {
        for (i in 0 until 4) {
            val a = actors[i]
            if (!a.active) continue
            val speed = 0.095f + (i % 2) * 0.02f
            a.x += (if (a.facingRight) speed else -speed) * dt
            a.phase += dt * 5.8f
            // Loop walkers smoothly across the duration
            if (a.facingRight && a.x > 1.18f) a.x = -0.16f
            if (!a.facingRight && a.x < -0.18f) a.x = 1.16f
        }
    }

    private fun updatePuddleJumping(dt: Float, isExiting: Boolean) {
        for (i in 0 until 3) {
            val a = actors[i]
            if (!a.active) continue
            if (!isExiting) {
                val dx = a.targetX - a.x
                if (abs(dx) > 0.015f) {
                    val step = (0.20f * dt).coerceAtMost(abs(dx))
                    a.x += if (dx > 0f) step else -step
                    a.facingRight = dx > 0f
                    a.locomotion = SeasonLocomotion.RUNNING
                    a.phase += dt * 9.5f
                    a.jumpOffset = 0f
                } else {
                    val prevSin = sin(a.jumpPhase)
                    a.jumpPhase += dt * 4.4f
                    val curSin = sin(a.jumpPhase)
                    if (curSin > 0f) {
                        a.locomotion = SeasonLocomotion.JUMPING
                        a.jumpOffset = curSin * 0.095f
                    } else {
                        a.locomotion = SeasonLocomotion.IDLE
                        a.jumpOffset = 0f
                        // Hit puddle splash moment
                        if (prevSin > 0f) {
                            spawnSplash(a.x, a.y, count = 6)
                            spawnRipple(a.x, a.y, maxRadius = 0.068f)
                        }
                    }
                    a.phase += dt * 3.0f
                }
            } else {
                val dir = if (i < 2) -1f else 1f
                a.jumpOffset = 0f
                a.locomotion = SeasonLocomotion.RUNNING
                a.facingRight = dir > 0f
                a.x += dir * 0.24f * dt
                a.phase += dt * 10.5f
            }
        }
    }

    private fun updatePaperBoats(dt: Float, isExiting: Boolean) {
        for (i in 0 until 3) {
            val a = actors[i]
            val boat = boats[i]
            if (!isExiting) {
                val dx = a.targetX - a.x
                if (abs(dx) > 0.014f) {
                    val step = (0.14f * dt).coerceAtMost(abs(dx))
                    a.x += if (dx > 0f) step else -step
                    a.facingRight = dx > 0f
                    a.locomotion = SeasonLocomotion.WALKING
                    a.phase += dt * 6.0f
                } else {
                    a.locomotion = SeasonLocomotion.SQUATTING
                    a.facingRight = true
                    a.phase += dt * 2.2f
                    if (!boat.active) {
                        boat.active = true
                        boat.x = a.x + 0.03f
                    }
                }
            } else {
                a.locomotion = SeasonLocomotion.WALKING
                a.facingRight = false
                a.x -= 0.19f * dt
                a.phase += dt * 7.2f
            }

            if (boat.active) {
                boat.phase += dt * 3.2f
                boat.x += (boat.speed + windStrength * 0.02f) * dt
                if (boat.x > 1.08f && !isExiting) {
                    boat.x = a.targetX + 0.03f
                    boat.speed = 0.042f + randomizer.nextFloat() * 0.045f
                }
            }
        }
    }

    private fun updateRaincoatFishing(dt: Float, isExiting: Boolean) {
        val fisher = actors[0]
        if (!isExiting) {
            val dx = fisher.targetX - fisher.x
            if (abs(dx) > 0.014f) {
                val step = (0.13f * dt).coerceAtMost(abs(dx))
                fisher.x += if (dx > 0f) step else -step
                fisher.facingRight = dx > 0f
                fisher.locomotion = SeasonLocomotion.WALKING
                fisher.phase += dt * 5.8f
            } else {
                fisher.locomotion = SeasonLocomotion.SITTING
                fisher.facingRight = true
                fisher.phase += dt * 2.0f
                if (fishCatchProgress > 0f) {
                    fishCatchProgress += dt * 0.70f
                    if (fishCatchProgress >= 1f) {
                        fishCatchProgress = 0f
                        fishCaughtCount++
                        spawnRipple(fishBobberX, fishBobberY, 0.06f)
                        nextFishTimer = 4.6f + randomizer.nextFloat() * 3.2f
                    }
                } else {
                    nextFishTimer -= dt
                    if (nextFishTimer <= 0f) fishCatchProgress = 0.01f
                }
            }
        } else {
            fishCatchProgress = 0f
            fisher.locomotion = SeasonLocomotion.WALKING
            fisher.facingRight = false
            fisher.x -= 0.19f * dt
            fisher.phase += dt * 7.2f
        }
    }

    private fun updateBicycleRide(dt: Float) {
        for (i in 0 until 2) {
            val c = actors[i]
            if (!c.active) continue
            val speed = 0.22f + i * 0.04f
            c.x += (if (c.facingRight) speed else -speed) * dt
            c.phase += dt * 8.0f
            // Spray puddle splashes as wheels cross the wet road
            if (rng.nextFloat() < dt * 7.5f && c.x in 0.05f..0.95f) {
                spawnSplash(c.x - (if (c.facingRight) 0.04f else -0.04f), c.y, count = 2)
                spawnRipple(c.x, c.y, 0.042f)
            }
            if (c.facingRight && c.x > 1.24f) c.x = -0.18f
            if (!c.facingRight && c.x < -0.24f) c.x = 1.20f
        }
    }

    private fun updateFrogs(dt: Float) {
        for (f in frogs) {
            if (!f.active) continue
            f.phase += dt * 3.2f
            if (f.croakPulse > 0f) {
                f.croakPulse = (f.croakPulse - dt * 1.8f).coerceAtLeast(0f)
            }
            f.hopTimer -= dt
            if (f.hopOffset > 0f || f.hopTimer <= 0f) {
                val t = (-f.hopTimer / 0.45f).coerceIn(0f, 1f)
                f.hopOffset = sin(t * Math.PI.toFloat()) * 0.065f
                f.x += (if (f.facingRight) 0.075f else -0.075f) * dt
                if (f.x > 0.88f) f.facingRight = false
                if (f.x < 0.12f) f.facingRight = true
                if (t >= 1f) {
                    f.hopOffset = 0f
                    f.hopTimer = 1.4f + randomizer.nextFloat() * 1.6f
                    f.croakPulse = 1.0f
                    spawnRipple(f.x, f.y, 0.045f)
                }
            }
        }
    }
}
