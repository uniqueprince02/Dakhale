package com.example.effects

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.effects.DetailedWinterVectorArt.drawCrystalSnowflake
import com.example.effects.DetailedWinterVectorArt.drawDetailedFish
import com.example.effects.DetailedWinterVectorArt.drawDetailedFishingHole
import com.example.effects.DetailedWinterVectorArt.drawDetailedHockeyGoal
import com.example.effects.DetailedWinterVectorArt.drawDetailedHockeyPlayer
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceBlock
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceFisher
import com.example.effects.DetailedWinterVectorArt.drawDetailedIgloo
import com.example.effects.DetailedWinterVectorArt.drawDetailedKite
import com.example.effects.DetailedWinterVectorArt.drawDetailedPolarBear
import com.example.effects.DetailedWinterVectorArt.drawDetailedSkater
import com.example.effects.DetailedWinterVectorArt.drawFineFrostWebs
import com.example.effects.DetailedWinterVectorArt.drawFrostedGlassSheen
import com.example.effects.DetailedWinterVectorArt.drawGlowingGlassRim
import com.example.effects.DetailedWinterVectorArt.drawLocalizedGlassCrack
import com.example.effects.DetailedWinterVectorArt.drawPanicBadge
import com.example.effects.DetailedWinterVectorArt.drawStarFlare
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val WINTER_FREEZE_INTRO_SEC = 2.4f
private const val SNOW_COUNT = 68
private const val GLITTER_COUNT = 16
private const val MAX_LOCAL_CRACKS = 12

/**
 * Helper applied to the Home card content underneath the frozen winter glass pane so it appears
 * frosted and slightly blurred through the ice.
 */
@Composable
internal fun winterFrostedContentModifier(
    freezeProgress: Float,
    reduceTransparency: Boolean,
    isLightMode: Boolean
): Modifier {
    val p = freezeProgress.coerceIn(0f, 1f)
    if (p <= 0.01f) return Modifier
    val fadeAlpha = 1f - (if (reduceTransparency) 0.16f else 0.42f) * p
    return if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !reduceTransparency &&
        !isLightMode
    ) {
        val radiusPx = (1.5f + 7.5f * p)
        Modifier.graphicsLayer {
            alpha = fadeAlpha
            renderEffect = createWinterContentBlur(radiusPx)
        }
    } else {
        Modifier.graphicsLayer { alpha = fadeAlpha }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun createWinterContentBlur(radiusPx: Float) =
    AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()

/**
 * Full-card frosted frozen-glass winter overlay with luminous glowing rim & travelling edge glints,
 * authentic shattered-glass crack lines (no spiderweb effect), multi-depth falling snow & diamond
 * ice glitter, and butter-smooth randomized miniature vector scenes:
 *   1) Skaters gliding with steady dual parallel blade-carve lines
 *   2) Kite kids gliding with colorful bowed-tail kites
 *   3) 3 ice igloo builders stacking shaded curved blocks & glowing lantern celebration
 *   4) Smooth beveled cut frozen-glass ice fishing hole & leaping fish
 *   5) 2-team × 3-player continuous 2-minute Ice Hockey match (with goals, puck physics & pill scoreboard)
 * - Occasional random Polar Bear roaming from unpredictable edges that roars and scares EVERY
 *   active member so they panic with `!` badges and sprint off-screen.
 */
@Composable
internal fun WinterFrozenGlassOverlay(
    isDark: Boolean,
    isVisible: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    powerProfile: EffectPowerProfile,
    onFreezeProgressChanged: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLightQuality = powerProfile.effectiveLightMode
    val dismissProgress = remember { Animatable(0f) }
    val controller = remember {
        WinterSceneController(seed = System.nanoTime()).also {
            if (reduceMotion) {
                it.startScene(WinterSceneType.ICE_HOCKEY)
                it.update(0.1f)
            }
        }
    }
    var elapsedSec by remember { mutableFloatStateOf(if (reduceMotion) WINTER_FREEZE_INTRO_SEC + 3.2f else 0f) }
    // Frame tick forces smooth Canvas redraw after mutating controller arrays in-place (zero GC)
    var frameTick by remember { mutableIntStateOf(0) }

    // Smoothed per-member render state eliminates tilt snap & idle leg-twitch jitter
    val smoothTiltDeg = remember { FloatArray(6) }
    val smoothStridePhase = remember { FloatArray(6) { it * 1.4f } }

    // Fixed zero-GC pool of localized character-triggered glass cracks that appear and fade out
    val crackX = remember { FloatArray(MAX_LOCAL_CRACKS) }
    val crackY = remember { FloatArray(MAX_LOCAL_CRACKS) }
    val crackAge = remember { FloatArray(MAX_LOCAL_CRACKS) { 99f } }
    val crackDuration = remember { FloatArray(MAX_LOCAL_CRACKS) { 2.0f } }
    val crackRadiusMul = remember { FloatArray(MAX_LOCAL_CRACKS) { 1f } }
    val crackSeed = remember { IntArray(MAX_LOCAL_CRACKS) }
    val lastMemberCrackX = remember { FloatArray(6) { -1f } }
    val lastMemberCrackY = remember { FloatArray(6) { -1f } }
    val memberCrackCooldown = remember { FloatArray(6) { it * 0.18f } }
    val bearCrackCooldown = remember { mutableFloatStateOf(0.4f) }
    val crackWriteIdx = remember { mutableIntStateOf(0) }
    val crackSeq = remember { mutableIntStateOf(1) }

    // Pre-allocated paths & snow/glitter particle pools (zero GC per frame)
    val outerCardPath = remember { Path() }
    val innerCutPath = remember { Path() }
    val frostRingPath = remember { Path() }
    val scratchPath = remember { Path() }

    val snowX = remember { FloatArray(SNOW_COUNT) { winterHashFloat(it * 19 + 7, 1) } }
    val snowY = remember { FloatArray(SNOW_COUNT) { winterHashFloat(it * 31 + 11, 2) } }
    val snowDepth = remember { FloatArray(SNOW_COUNT) { 0.35f + winterHashFloat(it * 43 + 3, 3) * 0.85f } }
    val snowPhase = remember { FloatArray(SNOW_COUNT) { winterHashFloat(it * 53 + 17, 4) * (2f * PI.toFloat()) } }

    val glitterX = remember { FloatArray(GLITTER_COUNT) { winterHashFloat(it * 29 + 5, 5) } }
    val glitterY = remember { FloatArray(GLITTER_COUNT) { winterHashFloat(it * 37 + 13, 6) } }
    val glitterPhase = remember { FloatArray(GLITTER_COUNT) { winterHashFloat(it * 61 + 23, 7) * (2f * PI.toFloat()) } }
    val glitterSpeed = remember { FloatArray(GLITTER_COUNT) { 1.4f + winterHashFloat(it * 71 + 31, 8) * 2.2f } }

    LaunchedEffect(isVisible, reduceMotion, isLightQuality) {
        if (reduceMotion) {
            elapsedSec = WINTER_FREEZE_INTRO_SEC + 3.2f
            onFreezeProgressChanged(1f)
            return@LaunchedEffect
        }
        if (!isVisible) return@LaunchedEffect

        var lastFrameNs = 0L
        var accumStep = 0f
        val minStep = if (isLightQuality) 1f / 30f else 0f
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs == 0L) {
                    lastFrameNs = frameNs
                } else {
                    val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceAtMost(0.04f)
                    lastFrameNs = frameNs
                    accumStep += dt
                    if (accumStep >= minStep) {
                        val step = accumStep
                        accumStep = 0f
                        elapsedSec += step
                        val rawFreeze = (elapsedSec / WINTER_FREEZE_INTRO_SEC).coerceIn(0f, 1f)
                        val eased = 1f - (1f - rawFreeze) * (1f - rawFreeze)
                        if (!isLightQuality && eased > 0.72f) {
                            controller.update(step)
                            // Age existing localized cracks and clear completed ones naturally
                            for (c in 0 until MAX_LOCAL_CRACKS) {
                                if (crackAge[c] < crackDuration[c]) {
                                    crackAge[c] += step
                                }
                            }
                            // Exponentially smooth character lean and advance stride strictly by actual speed
                            val tiltBlend = (step * 7.5f).coerceIn(0f, 1f)
                            val activeMembers = if (controller.currentScene == WinterSceneType.ICE_HOCKEY) {
                                6
                            } else if (controller.currentScene == WinterSceneType.ICE_FISHING) {
                                1
                            } else {
                                3
                            }
                            for (i in 0..5) {
                                val targetLean = (controller.memberVx[i] * 44f).coerceIn(-12f, 12f)
                                smoothTiltDeg[i] += (targetLean - smoothTiltDeg[i]) * tiltBlend
                                val speed = hypot(controller.memberVx[i], controller.memberVy[i])
                                val rate = if (controller.scareActive) {
                                    15f
                                } else {
                                    (speed * 42f).coerceIn(2.0f, 9.5f)
                                }
                                smoothStridePhase[i] = (smoothStridePhase[i] + step * rate) % (2f * PI.toFloat() * 100f)

                                if (i < activeMembers) {
                                    memberCrackCooldown[i] = (memberCrackCooldown[i] - step).coerceAtLeast(0f)
                                    val mx = controller.memberX[i]
                                    val my = controller.memberY[i]
                                    val onCard = mx in 0.04f..0.96f && my in 0.08f..0.95f
                                    val movedDist = if (lastMemberCrackX[i] < 0f) 1f else hypot(mx - lastMemberCrackX[i], my - lastMemberCrackY[i])
                                    if (onCard && speed > 0.032f && memberCrackCooldown[i] <= 0f && movedDist > 0.085f) {
                                        val slot = crackWriteIdx.intValue
                                        crackWriteIdx.intValue = (slot + 1) % MAX_LOCAL_CRACKS
                                        crackX[slot] = mx
                                        crackY[slot] = my
                                        crackAge[slot] = 0f
                                        crackDuration[slot] = if (controller.scareActive) 1.85f else 2.25f
                                        crackRadiusMul[slot] = if (controller.scareActive) 1.18f else 0.85f + (crackSeq.intValue % 4) * 0.12f
                                        crackSeed[slot] = crackSeq.intValue * 137 + i * 29
                                        crackSeq.intValue++
                                        lastMemberCrackX[i] = mx
                                        lastMemberCrackY[i] = my
                                        memberCrackCooldown[i] = if (controller.scareActive) 0.38f else 0.72f + (i % 3) * 0.22f
                                    }
                                }
                            }

                            // Heavy polar bear footsteps / roar spawn a bigger dramatic crack under the bear
                            if (controller.bearPhase != PolarBearPhase.WAITING) {
                                bearCrackCooldown.floatValue = (bearCrackCooldown.floatValue - step).coerceAtLeast(0f)
                                val bx = controller.bearX
                                val by = controller.bearY + 0.04f
                                if (bx in 0.05f..0.95f && by in 0.08f..0.95f && bearCrackCooldown.floatValue <= 0f) {
                                    val slot = crackWriteIdx.intValue
                                    crackWriteIdx.intValue = (slot + 1) % MAX_LOCAL_CRACKS
                                    crackX[slot] = bx
                                    crackY[slot] = by
                                    crackAge[slot] = 0f
                                    val roaring = controller.bearPhase == PolarBearPhase.ROARING
                                    crackDuration[slot] = if (roaring) 2.7f else 2.2f
                                    crackRadiusMul[slot] = if (roaring) 1.85f else 1.32f
                                    crackSeed[slot] = crackSeq.intValue * 193 + 17
                                    crackSeq.intValue++
                                    bearCrackCooldown.floatValue = if (roaring) 0.55f else 0.65f
                                }
                            } else {
                                bearCrackCooldown.floatValue = 0.25f
                            }
                        }
                        frameTick++
                        onFreezeProgressChanged((eased * (1f - dismissProgress.value)).coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    val pendingMelt = remember { mutableStateOf(false) }
    LaunchedEffect(pendingMelt.value) {
        if (pendingMelt.value) {
            dismissProgress.animateTo(1f, tween(durationMillis = 520, easing = LinearEasing))
            onFreezeProgressChanged(0f)
            onDismiss()
        }
    }

    val rawIntro = if (reduceMotion) 1f else (elapsedSec / WINTER_FREEZE_INTRO_SEC).coerceIn(0f, 1f)
    val freezeEased = (1f - (1f - rawIntro) * (1f - rawIntro)) * (1f - dismissProgress.value)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { }
        ) {
            // Read frameTick so Compose invalidates draw pass cleanly every frame
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f || freezeEased <= 0.005f) return@Canvas

            val scaleUnit = (1.18.dp.toPx()).coerceAtLeast(1.85f)
            val cornerPx = 28.dp.toPx()

            outerCardPath.reset()
            outerCardPath.addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )

            val isFullyFrozen = freezeEased >= 0.985f
            val baseFrostAlpha = if (reduceTransparency) 0.54f else if (isDark) 0.58f else 0.48f
            val iceBaseTop = if (isDark) Color(0xFF6DA6CE) else Color(0xFFA8D7F2)
            val iceBaseMid = if (isDark) Color(0xFF396991) else Color(0xFF6CAED8)
            val iceBaseBot = if (isDark) Color(0xFF1E4164) else Color(0xFF4F92BF)

            if (isFullyFrozen) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            iceBaseTop.copy(alpha = baseFrostAlpha * 0.96f),
                            iceBaseMid.copy(alpha = baseFrostAlpha * 0.88f),
                            iceBaseBot.copy(alpha = baseFrostAlpha * 0.96f)
                        )
                    ),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            } else {
                val openFrac = (1f - freezeEased).coerceIn(0f, 1f)
                buildJaggedIceOpening(
                    innerCutPath,
                    w * 0.5f,
                    h * 0.5f,
                    w * 0.46f * openFrac,
                    h * 0.44f * openFrac,
                    elapsedSec
                )
                frostRingPath.reset()
                frostRingPath.op(outerCardPath, innerCutPath, PathOperation.Difference)

                drawPath(
                    path = frostRingPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            iceBaseTop.copy(alpha = baseFrostAlpha * (0.55f + 0.45f * freezeEased)),
                            iceBaseMid.copy(alpha = baseFrostAlpha * 0.88f),
                            iceBaseBot.copy(alpha = baseFrostAlpha * 0.96f)
                        )
                    )
                )
                val frontAlpha = (1f - freezeEased * 0.15f).coerceIn(0f, 1f)
                drawPath(
                    path = innerCutPath,
                    color = Color(0xFF4FC3F7).copy(alpha = 0.28f * frontAlpha),
                    style = Stroke(width = 14.dp.toPx())
                )
                drawPath(
                    path = innerCutPath,
                    color = Color(0xFF81D4FA).copy(alpha = 0.58f * frontAlpha),
                    style = Stroke(width = 6.dp.toPx())
                )
                drawPath(
                    path = innerCutPath,
                    color = Color.White.copy(alpha = 0.94f * frontAlpha),
                    style = Stroke(width = 1.7.dp.toPx())
                )
            }

            clipPath(if (isFullyFrozen) outerCardPath else frostRingPath) {
                // Soft translucent condensation blooms
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE1F5FE).copy(alpha = 0.22f * freezeEased), Color.Transparent),
                        center = Offset(w * 0.18f, h * 0.20f),
                        radius = w * 0.36f
                    ),
                    radius = w * 0.36f,
                    center = Offset(w * 0.18f, h * 0.20f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFB3E5FC).copy(alpha = 0.18f * freezeEased), Color.Transparent),
                        center = Offset(w * 0.82f, h * 0.74f),
                        radius = w * 0.38f
                    ),
                    radius = w * 0.38f,
                    center = Offset(w * 0.82f, h * 0.74f)
                )

                // Diagonal frosted glass light sheen
                drawFrostedGlassSheen(
                    w = w,
                    h = h,
                    cornerPx = cornerPx,
                    alpha = freezeEased,
                    elapsedSec = elapsedSec,
                    reduceMotion = reduceMotion
                )

                // Soft corner condensation bloom + tapered top icicles (no permanent border cracks)
                drawFineFrostWebs(
                    w = w,
                    h = h,
                    alpha = freezeEased * 0.94f,
                    intensity = 1f,
                    includeIcicles = true,
                    includeCracks = false,
                    scratchPath = scratchPath
                )

                // Multi-depth falling snow with gentle sine sway + rotating crystal flakes
                val snowActive = if (isLightQuality) SNOW_COUNT / 2 else SNOW_COUNT
                for (i in 0 until snowActive) {
                    val d = snowDepth[i]
                    val fallSpeed = 0.048f + d * 0.082f
                    val driftSpeed = 0.012f + d * 0.014f
                    val tY = (snowY[i] + elapsedSec * fallSpeed) % 1.12f - 0.06f
                    val sway = sin(elapsedSec * (0.9f + d * 0.8f) + snowPhase[i]) * (0.022f + d * 0.015f)
                    val tX = (snowX[i] + elapsedSec * driftSpeed + sway + 1.2f) % 1.10f - 0.05f
                    val px = tX * w
                    val py = tY * h
                    val fade = (0.36f + d * 0.54f) * freezeEased

                    when {
                        i % 9 == 0 -> {
                            // Crisp rotating 6-branch crystalline snowflake
                            drawCrystalSnowflake(
                                cx = px,
                                cy = py,
                                radius = (2.8f + d * 2.5f).dp.toPx(),
                                alpha = fade * 0.84f,
                                rotationDeg = if (reduceMotion) 0f else elapsedSec * (14f + d * 18f) + i * 27f,
                                color = if (i % 18 == 0) Color(0xFFE1F5FE) else Color.White
                            )
                        }
                        d > 0.95f -> {
                            // Soft near-camera bokeh snow puff
                            val r = (2.2f + d * 1.4f).dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = fade * 0.72f), Color.Transparent),
                                    center = Offset(px, py),
                                    radius = r
                                ),
                                radius = r,
                                center = Offset(px, py)
                            )
                        }
                        else -> {
                            // Delicate crisp falling snow dot
                            val r = (0.75f + d * 0.85f).dp.toPx()
                            val col = if (i % 4 == 0) Color(0xFFCAE9FF) else Color.White
                            drawCircle(col.copy(alpha = fade * 0.88f), r, Offset(px, py))
                        }
                    }
                }

                // Shimmering 4-point diamond ice glitter flares across the frosted pane
                val glitterActive = if (isLightQuality) GLITTER_COUNT / 2 else GLITTER_COUNT
                for (i in 0 until glitterActive) {
                    val twinkle = if (reduceMotion) {
                        0.52f
                    } else {
                        val s = sin(elapsedSec * glitterSpeed[i] + glitterPhase[i])
                        (s * s * s).coerceAtLeast(0f)
                    }
                    if (twinkle < 0.08f) continue
                    val gx = glitterX[i] * w
                    val gy = glitterY[i] * h
                    val gr = (2.6f + (i % 3) * 1.1f).dp.toPx() * (0.65f + twinkle * 0.55f)
                    drawStarFlare(
                        cx = gx,
                        cy = gy,
                        r = gr,
                        color = if (i % 3 == 0) Color(0xFFE1F5FE) else Color.White,
                        alpha = twinkle * freezeEased * 0.92f,
                        path = scratchPath
                    )
                }

                if (!isLightQuality && freezeEased > 0.72f) {
                    val sceneAlpha = ((freezeEased - 0.72f) / 0.28f).coerceIn(0f, 1f)

                    // Localized character-triggered glass cracks that snap outward and fade away cleanly
                    val baseCrackR = 19f * scaleUnit
                    for (c in 0 until MAX_LOCAL_CRACKS) {
                        val dur = crackDuration[c]
                        val age = crackAge[c]
                        if (age >= 0f && age < dur) {
                            drawLocalizedGlassCrack(
                                cx = crackX[c] * w,
                                cy = crackY[c] * h,
                                baseRadius = baseCrackR * crackRadiusMul[c],
                                seed = crackSeed[c],
                                lifeFrac = age / dur,
                                alpha = sceneAlpha * 0.96f
                            )
                        }
                    }

                    when (controller.currentScene) {
                        WinterSceneType.SKATERS -> drawControlledSkaters(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha)
                        WinterSceneType.KITE_KIDS -> drawControlledKiteKids(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.IGLOO_BUILDERS -> drawControlledIglooBuilders(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.ICE_FISHING -> drawControlledIceFishing(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.ICE_HOCKEY -> drawControlledIceHockey(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                    }

                    // Occasional random polar bear roaming & roaring scare event across ANY active scene
                    if (controller.bearPhase != PolarBearPhase.WAITING) {
                        drawPolarBearVisitor(w, h, scaleUnit, controller, elapsedSec, sceneAlpha)
                    }
                }
            }

            // Luminous multi-layer frosted icy rim + travelling diamond edge glints
            val rimPulse = if (reduceMotion) 0.92f else 0.84f + 0.16f * sin(elapsedSec * 1.4f)
            drawGlowingGlassRim(
                cornerPx = cornerPx,
                rimColor = Color(0xFF81D4FA),
                coreColor = Color(0xFFE1F5FE),
                alpha = freezeEased,
                pulse = rimPulse,
                elapsedSec = elapsedSec,
                enableGlint = !reduceMotion
            )
        }

        if (freezeEased > 0.25f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(enabled = !pendingMelt.value) {
                        if (reduceMotion) {
                            onFreezeProgressChanged(0f)
                            onDismiss()
                        } else {
                            pendingMelt.value = true
                        }
                    }
                    .testTag("winter_frozen_dismiss_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0E1D2E).copy(alpha = 0.52f * freezeEased))
                        .border(0.85.dp, Color(0xFFE1F5FE).copy(alpha = 0.72f * freezeEased), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Melt winter frost effect",
                        tint = Color.White.copy(alpha = 0.94f * freezeEased),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun buildJaggedIceOpening(
    path: Path,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    elapsedSec: Float
) {
    path.reset()
    val steps = 48
    for (i in 0 until steps) {
        val a = (i.toFloat() / steps) * (2f * PI.toFloat())
        val jag = 1f +
            0.09f * sin(a * 5f + 0.4f) +
            0.055f * cos(a * 9f - elapsedSec * 0.4f) +
            0.035f * sin(a * 14f)
        val px = cx + cos(a) * rx * jag
        val py = cy + sin(a) * ry * jag
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
}

private fun DrawScope.drawMemberTrail(
    memberIdx: Int,
    ctrl: WinterSceneController,
    w: Float,
    h: Float,
    alpha: Float,
    tint: Color = Color(0xFFE1F5FE),
    bladeSeparationDp: Float = 2.4f,
    scratchPath: Path? = null
) {
    val count = ctrl.trailCount[memberIdx]
    if (count < 2) return
    val cap = ctrl.trailCapacity
    val base = memberIdx * cap
    val oldest = (ctrl.trailHead[memberIdx] - count + cap) % cap
    val halfSep = bladeSeparationDp.dp.toPx() * 0.5f
    val outerW = 1.6.dp.toPx()
    val coreW = 0.8.dp.toPx()
    var lastPx = 0f
    var lastPy = 0f
    var hasLast = false

    for (k in 0 until count - 1) {
        val i0 = (oldest + k) % cap
        val i1 = (oldest + k + 1) % cap
        val x0 = ctrl.trailX[base + i0] * w
        val y0 = ctrl.trailY[base + i0] * h
        val x1 = ctrl.trailX[base + i1] * w
        val y1 = ctrl.trailY[base + i1] * h
        val dx = x1 - x0
        val dy = y1 - y0
        val segLen = hypot(dx, dy)
        // Skip wrap-around jumps between scenes or stationary duplicates
        if (segLen < 0.35f || abs(dx) > w * 0.22f || abs(dy) > h * 0.22f) continue

        // Constant perpendicular offset (no sliding-buffer wobble jitter!)
        val nx = -dy / segLen
        val ny = dx / segLen
        val frac = (k + 1).toFloat() / count
        val segAlpha = frac * frac * alpha

        val l0 = Offset(x0 + nx * halfSep, y0 + ny * halfSep)
        val l1 = Offset(x1 + nx * halfSep, y1 + ny * halfSep)
        val r0 = Offset(x0 - nx * halfSep, y0 - ny * halfSep)
        val r1 = Offset(x1 - nx * halfSep, y1 - ny * halfSep)

        // Outer soft frosty etched groove (both parallel blades)
        drawLine(color = tint.copy(alpha = 0.44f * segAlpha), start = l0, end = l1, strokeWidth = outerW, cap = StrokeCap.Round)
        drawLine(color = tint.copy(alpha = 0.44f * segAlpha), start = r0, end = r1, strokeWidth = outerW, cap = StrokeCap.Round)
        // Crisp bright ice blade core highlight (both parallel blades)
        drawLine(color = Color.White.copy(alpha = 0.88f * segAlpha), start = l0, end = l1, strokeWidth = coreW, cap = StrokeCap.Round)
        drawLine(color = Color.White.copy(alpha = 0.88f * segAlpha), start = r0, end = r1, strokeWidth = coreW, cap = StrokeCap.Round)

        lastPx = x1
        lastPy = y1
        hasLast = true
    }

    // Glittering ice-spray mist right behind fast-moving skate blades
    val speed = hypot(ctrl.memberVx[memberIdx], ctrl.memberVy[memberIdx])
    if (hasLast && speed > 0.05f) {
        val dirSign = if (ctrl.memberFacingLeft[memberIdx]) 1f else -1f
        val shimmer = 0.55f + 0.45f * sin(ctrl.totalElapsedSec * 12f + memberIdx * 2.2f)
        drawCircle(
            color = Color.White.copy(alpha = 0.72f * shimmer * alpha),
            radius = 1.2.dp.toPx(),
            center = Offset(lastPx + dirSign * 3.4.dp.toPx(), lastPy - 1.1.dp.toPx())
        )
        drawCircle(
            color = tint.copy(alpha = 0.56f * (1f - shimmer * 0.30f) * alpha),
            radius = 0.9.dp.toPx(),
            center = Offset(lastPx + dirSign * 6.0.dp.toPx(), lastPy + 0.6.dp.toPx())
        )
        if (scratchPath != null && shimmer > 0.76f) {
            drawStarFlare(
                cx = lastPx + dirSign * 4.8.dp.toPx(),
                cy = lastPy - 1.8.dp.toPx(),
                r = 2.4.dp.toPx() * shimmer,
                color = Color.White,
                alpha = 0.78f * alpha,
                path = scratchPath
            )
        }
    }
}

private fun DrawScope.drawControlledSkaters(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    smoothTiltDeg: FloatArray,
    smoothStridePhase: FloatArray,
    elapsedSec: Float,
    alpha: Float
) {
    val coats = arrayOf(
        Color(0xFFF5EFE6) to Color(0xFFD6C7B2),
        Color(0xFF42A5F5) to Color(0xFF1565C0),
        Color(0xFF8D6E63) to Color(0xFF5D4037)
    )
    val hats = arrayOf(Color(0xFFE53935), Color(0xFF26A69A), Color(0xFFFFB300))
    val scarves = arrayOf(Color(0xFFD32F2F), Color(0xFFFFCA28), Color(0xFF66BB6A))
    val skins = arrayOf(Color(0xFFFFDBBE), Color(0xFFFAD1AF), Color(0xFFDFB08C))

    for (idx in 0..2) {
        drawMemberTrail(idx, ctrl, w, h, alpha, bladeSeparationDp = 2.6f)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.30f * alpha),
            topLeft = Offset(cx - 7.0f * s, cy - 1.2f * s),
            size = Size(14.0f * s, 3.0f * s)
        )
        val glideBob = sin(smoothStridePhase[idx] * 0.9f) * 0.5f * s

        rotate(degrees = smoothTiltDeg[idx], pivot = Offset(cx, cy)) {
            drawDetailedSkater(
                cx = cx,
                cy = cy + glideBob,
                s = s,
                coatPrimary = coats[idx].first,
                coatShade = coats[idx].second,
                hatColor = hats[idx],
                scarfColor = scarves[idx],
                skinColor = skins[idx],
                facingLeft = ctrl.memberFacingLeft[idx],
                stridePhase = smoothStridePhase[idx],
                alpha = alpha
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(cx, cy - 23f * s, s, elapsedSec, idx, alpha)
        }
    }
}

private fun DrawScope.drawControlledKiteKids(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    smoothTiltDeg: FloatArray,
    smoothStridePhase: FloatArray,
    elapsedSec: Float,
    alpha: Float,
    path: Path
) {
    val coats = arrayOf(
        Color(0xFFEF5350) to Color(0xFFC62828),
        Color(0xFF29B6F6) to Color(0xFF0277BD),
        Color(0xFF66BB6A) to Color(0xFF2E7D32)
    )
    val hats = arrayOf(Color(0xFFFFCA28), Color(0xFFEC407A), Color(0xFFAB47BC))
    val scarves = arrayOf(Color(0xFFFFFFFF), Color(0xFFFFD54F), Color(0xFFFF8A65))
    val skins = arrayOf(Color(0xFFFFDBBE), Color(0xFFF5C9A5), Color(0xFFDAAD86))
    val kiteColors = arrayOf(
        Color(0xFFE53935) to Color(0xFFFFCA28),
        Color(0xFFFFA726) to Color(0xFFFFEE58),
        Color(0xFF26C6DA) to Color(0xFFAB47BC)
    )
    val stringCol = Color.White.copy(alpha = 0.78f * alpha)

    for (i in 0..2) {
        drawMemberTrail(i, ctrl, w, h, alpha * 0.85f, bladeSeparationDp = 2.2f, scratchPath = path)
        val kx = ctrl.memberX[i] * w
        val baseY = ctrl.memberY[i] * h
        if (kx < -36 * s || kx > w + 36 * s || baseY < -36 * s || baseY > h + 36 * s) continue
        val glideBob = if (ctrl.scareActive) {
            abs(sin(elapsedSec * 13f + i * 1.7f)) * 2.2f * s
        } else {
            sin(smoothStridePhase[i] * 0.85f) * 0.55f * s
        }
        val ky = baseY - glideBob

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.28f * alpha),
            topLeft = Offset(kx - 6.4f * s, baseY - 0.9f * s),
            size = Size(12.8f * s, 2.8f * s)
        )
        if (!ctrl.scareActive) {
            val kiteX = kx + (if (ctrl.kiteEnterFromRight) 18 + i * 5 else -(18 + i * 5)) * s + sin(elapsedSec * 2.1f + i) * 4.0f * s
            val kiteY = (ky - 36 * s).coerceAtLeast(h * 0.08f) + cos(elapsedSec * 1.8f + i) * 2.0f * s
            val handX = kx + (if (ctrl.memberFacingLeft[i]) -4.5f else 4.5f) * s
            val handY = ky - 10.5f * s
            path.reset()
            path.moveTo(handX, handY)
            path.quadraticTo((handX + kiteX) * 0.5f, handY - 8f * s, kiteX, kiteY + 4.5f * s)
            drawPath(path, stringCol, style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round))
            drawDetailedKite(
                cx = kiteX,
                cy = kiteY,
                s = s * 0.95f,
                primary = kiteColors[i].first,
                secondary = kiteColors[i].second,
                elapsedSec = elapsedSec,
                seed = i,
                alpha = alpha,
                path = path
            )
        }
        rotate(degrees = smoothTiltDeg[i], pivot = Offset(kx, baseY)) {
            drawDetailedSkater(
                cx = kx,
                cy = ky,
                s = s * 0.96f,
                coatPrimary = coats[i].first,
                coatShade = coats[i].second,
                hatColor = hats[i],
                scarfColor = scarves[i],
                skinColor = skins[i],
                facingLeft = ctrl.memberFacingLeft[i],
                stridePhase = smoothStridePhase[i],
                alpha = alpha
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(kx, ky - 22f * s, s, elapsedSec, i, alpha)
        }
    }
}

private fun DrawScope.drawControlledIglooBuilders(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    smoothTiltDeg: FloatArray,
    smoothStridePhase: FloatArray,
    elapsedSec: Float,
    alpha: Float,
    path: Path
) {
    val iglooCx = ctrl.iglooX * w
    val iglooBaseY = ctrl.iglooY * h
    val p = (ctrl.sceneElapsedSec / ctrl.currentScene.defaultDurationSec).coerceIn(0f, 1f)
    val buildFrac = ((p - 0.04f) / 0.62f).coerceIn(0f, 1f)

    drawDetailedIgloo(
        cx = iglooCx,
        baseY = iglooBaseY,
        radius = 19.5f * s,
        buildFrac = buildFrac,
        elapsedSec = elapsedSec,
        alpha = alpha,
        clipPath = path
    )

    val coats = arrayOf(
        Color(0xFFF5EFE6) to Color(0xFFD6C7B2),
        Color(0xFF42A5F5) to Color(0xFF1565C0),
        Color(0xFF8D6E63) to Color(0xFF5D4037)
    )
    val hats = arrayOf(Color(0xFFE53935), Color(0xFFFFCA28), Color(0xFF26A69A))
    val scarves = arrayOf(Color(0xFFEF5350), Color(0xFF4FC3F7), Color(0xFF66BB6A))
    val skins = arrayOf(Color(0xFFFFDBBE), Color(0xFFF5C9A5), Color(0xFFDAAD86))

    for (idx in 0..2) {
        drawMemberTrail(idx, ctrl, w, h, alpha * 0.78f, bladeSeparationDp = 2.1f, scratchPath = path)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue
        val scared = ctrl.shortSceneScared[idx]
        val carryCycle = (elapsedSec * 0.56f + idx * 0.37f) % 1f
        val celebrate = buildFrac >= 0.95f && !scared
        val glideBob = when {
            scared -> abs(sin(elapsedSec * 13f + idx)) * 2.2f * s
            celebrate -> abs(sin(elapsedSec * 4.2f + idx * 1.4f)) * 2.0f * s
            else -> sin(smoothStridePhase[idx] * 0.85f) * 0.45f * s
        }
        val carryingBlock = !celebrate && !scared && carryCycle >= 0.5f

        drawOval(Color(0xFF0A1E33).copy(alpha = 0.28f * alpha), Offset(cx - 6.2f * s, cy - 1.1f * s), Size(12.4f * s, 2.8f * s))
        rotate(degrees = smoothTiltDeg[idx], pivot = Offset(cx, cy)) {
            drawDetailedSkater(
                cx = cx,
                cy = cy - glideBob,
                s = s * 0.95f,
                coatPrimary = coats[idx].first,
                coatShade = coats[idx].second,
                hatColor = hats[idx],
                scarfColor = scarves[idx],
                skinColor = skins[idx],
                facingLeft = ctrl.memberFacingLeft[idx],
                stridePhase = smoothStridePhase[idx],
                alpha = alpha
            )
            if (carryingBlock) {
                drawDetailedIceBlock(cx, cy - glideBob - 23.0f * s, s * 1.05f, alpha)
            }
        }
        if (scared) {
            drawPanicBadge(cx, cy - glideBob - 22f * s, s, elapsedSec, idx, alpha)
        }
    }
}

private fun DrawScope.drawControlledIceFishing(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    smoothTiltDeg: FloatArray,
    smoothStridePhase: FloatArray,
    elapsedSec: Float,
    alpha: Float,
    path: Path
) {
    val holeCx = ctrl.fishingHoleX * w
    val holeCy = ctrl.fishingHoleY * h
    val side = ctrl.fishingSideSign
    val p = (ctrl.sceneElapsedSec / ctrl.currentScene.defaultDurationSec).coerceIn(0f, 1f)

    val cutEase = (p / 0.22f).coerceIn(0f, 1f)
    val holeRx = 16.5f * s * cutEase
    val holeRy = 7.4f * s * cutEase
    val slideOffset = ((p - 0.12f) / 0.20f).coerceIn(0f, 1f) * 32f * s * side

    drawDetailedFishingHole(
        cx = holeCx,
        cy = holeCy,
        rx = holeRx,
        ry = holeRy,
        slideOffsetX = slideOffset,
        elapsedSec = elapsedSec,
        alpha = alpha
    )

    if (p in 0.02f..0.24f) {
        val sparkA = (1f - abs(p - 0.13f) / 0.11f).coerceIn(0f, 1f) * alpha
        for (k in 0..7) {
            val a = k * (PI.toFloat() / 4f) + elapsedSec * 5f
            drawStarFlare(
                cx = holeCx + cos(a) * (holeRx + 3.5f * s),
                cy = holeCy + sin(a) * (holeRy + 2.2f * s),
                r = 2.6f * s,
                color = Color.White,
                alpha = sparkA,
                path = path
            )
        }
    }

    val fisherCx = ctrl.memberX[0] * w
    val fisherCy = ctrl.memberY[0] * h
    val scared = ctrl.fisherScared
    val fishCycle = ((p - 0.36f) / 0.46f).coerceIn(0f, 1f)
    val fishJumping = !scared && p in 0.48f..0.82f

    drawMemberTrail(0, ctrl, w, h, alpha * 0.80f, bladeSeparationDp = 2.1f, scratchPath = path)

    if (fisherCx > -36 * s && fisherCx < w + 36 * s && fisherCy > -36 * s && fisherCy < h + 36 * s) {
        val hop = if (scared) abs(sin(elapsedSec * 13f)) * 2.2f * s else 0f
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.32f * alpha), Offset(fisherCx - 7.8f * s, fisherCy - 1.2f * s), Size(15.6f * s, 3.2f * s))

        if (scared) {
            rotate(degrees = smoothTiltDeg[0], pivot = Offset(fisherCx, fisherCy)) {
                drawDetailedSkater(
                    cx = fisherCx,
                    cy = fisherCy - hop,
                    s = s,
                    coatPrimary = Color(0xFFD84315),
                    coatShade = Color(0xFF9C2E0C),
                    hatColor = Color(0xFF37474F),
                    scarfColor = Color(0xFFFFCA28),
                    skinColor = Color(0xFFFFD6B3),
                    facingLeft = ctrl.memberFacingLeft[0],
                    stridePhase = smoothStridePhase[0],
                    alpha = alpha
                )
            }
            drawPanicBadge(fisherCx, fisherCy - hop - 22f * s, s, elapsedSec, 0, alpha)
        } else {
            val rodTip = drawDetailedIceFisher(
                cx = fisherCx,
                cy = fisherCy,
                s = s,
                facingLeft = ctrl.memberFacingLeft[0],
                fishTugging = fishJumping,
                elapsedSec = elapsedSec,
                alpha = alpha,
                path = path
            )
            if (p in 0.22f..0.88f) {
                val waterTarget = if (fishJumping) {
                    val jumpP = ((fishCycle - 0.26f) / 0.74f).coerceIn(0f, 1f)
                    val arc = sin(jumpP * PI.toFloat())
                    Offset(holeCx, holeCy - (2.5f + arc * 19f) * s)
                } else {
                    Offset(holeCx, holeCy)
                }
                drawLine(Color.White.copy(alpha = 0.82f * alpha), rodTip, waterTarget, 0.85.dp.toPx(), StrokeCap.Round)
            }
        }
    }

    if (fishJumping) {
        val jumpP = ((fishCycle - 0.26f) / 0.74f).coerceIn(0f, 1f)
        val arc = sin(jumpP * PI.toFloat())
        val fishY = holeCy - (2.5f + arc * 19f) * s
        val tilt = -cos(jumpP * PI.toFloat()) * 42f
        drawDetailedFish(holeCx, fishY, s * 1.05f, tilt, alpha, path)
        val dropA = (1f - jumpP) * 0.90f * alpha
        val dropCol = Color(0xFF81D4FA).copy(alpha = dropA)
        drawCircle(dropCol, 1.3f * s, Offset(holeCx - (6.5f + jumpP * 4f) * s, holeCy - (2.5f + arc * 7f) * s))
        drawCircle(dropCol, 1.1f * s, Offset(holeCx + (6.8f + jumpP * 3.5f) * s, holeCy - (2.0f + arc * 6f) * s))
        drawCircle(Color.White.copy(alpha = dropA), 0.9f * s, Offset(holeCx - 3f * s, holeCy - (3f + arc * 9f) * s))
    }
}

private fun DrawScope.drawControlledIceHockey(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    smoothTiltDeg: FloatArray,
    smoothStridePhase: FloatArray,
    elapsedSec: Float,
    alpha: Float,
    path: Path
) {
    val rinkTop = h * 0.24f
    val rinkBot = h * 0.86f
    val rinkMidX = w * 0.50f
    val rinkMidY = (rinkTop + rinkBot) * 0.5f

    // Crisp subtle ice-rink markings (center red line, faceoff circle, blue lines)
    val lineStroke = 1.25.dp.toPx()
    drawLine(Color(0xFFEF5350).copy(alpha = 0.28f * alpha), Offset(rinkMidX, rinkTop), Offset(rinkMidX, rinkBot), lineStroke)
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.26f * alpha), radius = h * 0.13f, center = Offset(rinkMidX, rinkMidY), style = Stroke(lineStroke))
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.42f * alpha), radius = 2.4.dp.toPx(), center = Offset(rinkMidX, rinkMidY))
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.30f, rinkTop), Offset(w * 0.30f, rinkBot), lineStroke)
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.70f, rinkTop), Offset(w * 0.70f, rinkBot), lineStroke)

    // Left & right detailed hockey goal nets
    val goalTop = h * 0.45f
    val goalBot = h * 0.67f
    val goalH = goalBot - goalTop
    val goalDepth = 11.5f * s
    val leftGoalX = w * 0.06f
    val rightGoalX = w * 0.94f - goalDepth

    drawDetailedHockeyGoal(leftGoalX, goalTop, goalDepth, goalH, isLeft = true, alpha = alpha)
    drawDetailedHockeyGoal(rightGoalX, goalTop, goalDepth, goalH, isLeft = false, alpha = alpha)

    // Sleek frosted pill scoreboard at top-center (Team Red vs Team Blue)
    val pillW = 46f * s
    val pillH = 7.4f * s
    val pillTop = h * 0.10f
    drawRoundRect(
        color = Color(0xFF0A1E33).copy(alpha = 0.44f * alpha),
        topLeft = Offset(rinkMidX - pillW * 0.5f, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.35f * alpha),
        topLeft = Offset(rinkMidX - pillW * 0.5f, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
        style = Stroke(width = 0.7.dp.toPx())
    )
    val pipR = 1.65f * s
    val pipGap = 3.8f * s
    val pipY = pillTop + pillH * 0.5f
    for (r in 0 until 5) {
        val lit = r < ctrl.redScore.coerceAtMost(5)
        drawCircle(
            color = (if (lit) Color(0xFFEF5350) else Color.White.copy(alpha = 0.18f)).copy(alpha = (if (lit) 0.96f else 0.35f) * alpha),
            radius = pipR,
            center = Offset(rinkMidX - 4.2f * s - r * pipGap, pipY)
        )
    }
    drawLine(Color.White.copy(alpha = 0.65f * alpha), Offset(rinkMidX, pillTop + 1.5f * s), Offset(rinkMidX, pillTop + pillH - 1.5f * s), 0.9.dp.toPx(), StrokeCap.Round)
    for (b in 0 until 5) {
        val lit = b < ctrl.blueScore.coerceAtMost(5)
        drawCircle(
            color = (if (lit) Color(0xFF42A5F5) else Color.White.copy(alpha = 0.18f)).copy(alpha = (if (lit) 0.96f else 0.35f) * alpha),
            radius = pipR,
            center = Offset(rinkMidX + 4.2f * s + b * pipGap, pipY)
        )
    }

    // Rock-steady 2-line parallel fading skate tracks behind all 6 hockey players
    for (i in 0..5) {
        val tint = if (i < 3) Color(0xFFFFCDD2) else Color(0xFFBBDEFB)
        drawMemberTrail(i, ctrl, w, h, alpha * 0.80f, tint = tint, bladeSeparationDp = 2.1f, scratchPath = path)
    }

    // Sliding black hockey puck with soft glowing halo
    val puckPxX = ctrl.puckX * w
    val puckPxY = ctrl.puckY * h
    drawCircle(Color.White.copy(alpha = 0.56f * alpha), radius = 3.5f * s, center = Offset(puckPxX, puckPxY))
    drawOval(Color(0xFF101820).copy(alpha = 0.96f * alpha), Offset(puckPxX - 2.3f * s, puckPxY - 1.4f * s), Size(4.6f * s, 2.8f * s))
    drawOval(Color.White.copy(alpha = 0.42f * alpha), Offset(puckPxX - 1.5f * s, puckPxY - 1.0f * s), Size(2.2f * s, 0.9f * s))

    // Draw all 6 hockey players with exponentially smoothed tilt & velocity-scaled stride
    for (i in 0..5) {
        val cx = ctrl.memberX[i] * w
        val cy = ctrl.memberY[i] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.30f * alpha), Offset(cx - 6.6f * s, cy - 1.1f * s), Size(13.2f * s, 2.8f * s))
        val isRed = i < 3
        val teamPrimary = if (isRed) Color(0xFFE53935) else Color(0xFF1E88E5)
        val teamAccent = if (isRed) Color(0xFFFFEBEE) else Color(0xFFE3F2FD)
        rotate(degrees = smoothTiltDeg[i], pivot = Offset(cx, cy)) {
            drawDetailedHockeyPlayer(
                cx = cx,
                cy = cy,
                s = s * 0.92f,
                teamPrimary = teamPrimary,
                teamAccent = teamAccent,
                facingLeft = ctrl.memberFacingLeft[i],
                stridePhase = smoothStridePhase[i],
                alpha = alpha
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(cx, cy - 21f * s, s, elapsedSec, i, alpha)
        }
    }

    // Goal celebration twinkling diamond star burst
    if (ctrl.goalFlashTimer > 0f) {
        val flashFrac = (ctrl.goalFlashTimer / 1.6f).coerceIn(0f, 1f)
        val goalColor = if (ctrl.lastGoalTeam == 0) Color(0xFFFF8A80) else Color(0xFF81D4FA)
        val redScoredRight = ctrl.redAttacksRight && ctrl.lastGoalTeam == 0
        val blueScoredRight = !ctrl.redAttacksRight && ctrl.lastGoalTeam == 1
        val burstAtRightNet = redScoredRight || blueScoredRight
        val burstX = if (burstAtRightNet) rightGoalX + goalDepth * 0.5f else leftGoalX + goalDepth * 0.5f
        val burstY = rinkMidY
        for (k in 0..11) {
            val a = k * (PI.toFloat() / 6f) + elapsedSec * 4f
            val r = (1f - flashFrac) * 38 * s + 6 * s
            drawStarFlare(
                cx = burstX + cos(a) * r,
                cy = burstY + sin(a) * r,
                r = (2.8f + flashFrac * 2.4f) * s,
                color = if (k % 2 == 0) Color.White else goalColor,
                alpha = flashFrac * alpha,
                path = path
            )
        }
    }
}

private fun DrawScope.drawPolarBearVisitor(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    alpha: Float
) {
    val bx = ctrl.bearX * w
    val by = ctrl.bearY * h
    if (bx < -48 * s || bx > w + 48 * s || by < -36 * s || by > h + 36 * s) return

    if (ctrl.bearPhase == PolarBearPhase.ROARING || ctrl.scarePulseRadius < 0.75f) {
        val pulseR = ctrl.scarePulseRadius * minOf(w, h) * 0.72f
        if (pulseR > 4f) {
            val ringAlpha = ((1f - ctrl.scarePulseRadius / 1.0f).coerceIn(0f, 1f)) * 0.78f * alpha
            drawCircle(Color(0xFFE1F5FE).copy(alpha = ringAlpha), radius = pulseR, center = Offset(bx, by), style = Stroke(2.6.dp.toPx()))
            drawCircle(Color(0xFFFF8A80).copy(alpha = ringAlpha * 0.60f), radius = pulseR * 0.78f, center = Offset(bx, by), style = Stroke(1.3.dp.toPx()))
        }
    }

    drawOval(
        color = Color(0xFF0A1E33).copy(alpha = 0.36f * alpha),
        topLeft = Offset(bx - 16f * s, by + 5.2f * s),
        size = Size(32f * s, 6.2f * s)
    )

    drawDetailedPolarBear(
        cx = bx,
        cy = by,
        s = s * 1.15f,
        facingLeft = ctrl.bearFacingLeft,
        isRoaring = ctrl.bearPhase == PolarBearPhase.ROARING,
        walkPhase = elapsedSec * 7.2f,
        alpha = alpha
    )
}

private fun winterHashFloat(seed: Int, salt: Int): Float {
    var v = seed xor (salt * 0x45d9f3b)
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = (v ushr 16) xor v
    return ((v and 0x7FFFFFFF) % 10000) / 10000f
}
