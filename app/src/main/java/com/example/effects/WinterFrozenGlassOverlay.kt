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
import com.example.effects.DetailedWinterVectorArt.drawBorderEdgeCrack
import com.example.effects.DetailedWinterVectorArt.drawCrystalSnowflake
import com.example.effects.DetailedWinterVectorArt.drawDetailedFish
import com.example.effects.DetailedWinterVectorArt.drawDetailedFishBucket
import com.example.effects.DetailedWinterVectorArt.drawDetailedFishingHole
import com.example.effects.DetailedWinterVectorArt.drawDetailedHockeyGoal
import com.example.effects.DetailedWinterVectorArt.drawDetailedHockeyPlayer
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceAuger
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceSled
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceFisher
import com.example.effects.DetailedWinterVectorArt.drawDetailedIgloo
import com.example.effects.DetailedWinterVectorArt.drawDetailedKite
import com.example.effects.DetailedWinterVectorArt.drawDetailedPenguin
import com.example.effects.DetailedWinterVectorArt.drawDetailedPolarBear
import com.example.effects.DetailedWinterVectorArt.drawDetailedSkater
import com.example.effects.DetailedWinterVectorArt.drawDetailedTrophy
import com.example.effects.DetailedWinterVectorArt.drawFineFrostWebs
import com.example.effects.DetailedWinterVectorArt.drawFrostedGlassSheen
import com.example.effects.DetailedWinterVectorArt.drawGlowingGlassRim
import com.example.effects.DetailedWinterVectorArt.drawHuddleSpeechBubble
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

    // Fixed zero-GC pool of BORDER-EDGE-ONLY glass cracks that appear at the outer rim & fade away
    val crackEdge = remember { IntArray(MAX_LOCAL_CRACKS) } // 0=left, 1=right, 2=top, 3=bottom
    val crackAnchor = remember { FloatArray(MAX_LOCAL_CRACKS) }
    val crackAge = remember { FloatArray(MAX_LOCAL_CRACKS) { 99f } }
    val crackDuration = remember { FloatArray(MAX_LOCAL_CRACKS) { 2.1f } }
    val crackRadiusMul = remember { FloatArray(MAX_LOCAL_CRACKS) { 1f } }
    val crackSeed = remember { IntArray(MAX_LOCAL_CRACKS) }
    val memberCrackCooldown = remember { FloatArray(6) { it * 0.22f } }
    val bearCrackCooldown = remember { mutableFloatStateOf(0.4f) }
    val ambientEdgeCrackCooldown = remember { mutableFloatStateOf(1.1f) }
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
                            val activeMembers = when (controller.currentScene) {
                                WinterSceneType.ICE_HOCKEY -> 6
                                WinterSceneType.ICE_FISHING -> 1
                                WinterSceneType.PENGUIN_SQUAD -> controller.penguinCount
                                else -> 3
                            }
                            for (i in 0..5) {
                                val targetLean = (controller.memberVx[i] * 44f).coerceIn(-12f, 12f)
                                smoothTiltDeg[i] += (targetLean - smoothTiltDeg[i]) * tiltBlend
                                val speed = hypot(controller.memberVx[i], controller.memberVy[i])
                                val rate = when {
                                    controller.scareActive -> 14.5f
                                    speed < 0.02f -> 1.15f
                                    else -> (speed * 26f).coerceIn(2.6f, 7.6f)
                                }
                                smoothStridePhase[i] = (smoothStridePhase[i] + step * rate) % (2f * PI.toFloat() * 100f)

                                // Spawn cracks STRICTLY when a character glides near an outer border edge!
                                if (i < activeMembers) {
                                    memberCrackCooldown[i] = (memberCrackCooldown[i] - step).coerceAtLeast(0f)
                                    val mx = controller.memberX[i]
                                    val my = controller.memberY[i]
                                    val nearEdgeIdx = when {
                                        mx in 0.0f..0.15f && my in 0.08f..0.92f -> 0 // left border
                                        mx in 0.85f..1.0f && my in 0.08f..0.92f -> 1 // right border
                                        my in 0.0f..0.17f && mx in 0.08f..0.92f -> 2 // top border
                                        my in 0.83f..1.0f && mx in 0.08f..0.92f -> 3 // bottom border
                                        else -> -1
                                    }
                                    if (nearEdgeIdx >= 0 && speed > 0.03f && memberCrackCooldown[i] <= 0f) {
                                        val slot = crackWriteIdx.intValue
                                        crackWriteIdx.intValue = (slot + 1) % MAX_LOCAL_CRACKS
                                        crackEdge[slot] = nearEdgeIdx
                                        crackAnchor[slot] = if (nearEdgeIdx <= 1) my else mx
                                        crackAge[slot] = 0f
                                        crackDuration[slot] = 2.15f
                                        crackRadiusMul[slot] = 0.85f + (crackSeq.intValue % 3) * 0.14f
                                        crackSeed[slot] = crackSeq.intValue * 137 + i * 29
                                        crackSeq.intValue++
                                        memberCrackCooldown[i] = if (controller.scareActive) 0.55f else 0.95f
                                    }
                                }
                            }

                            // Subtle periodic border-edge frost crack so ice boundary feels alive (never in center)
                            ambientEdgeCrackCooldown.floatValue = (ambientEdgeCrackCooldown.floatValue - step).coerceAtLeast(0f)
                            if (ambientEdgeCrackCooldown.floatValue <= 0f) {
                                val slot = crackWriteIdx.intValue
                                crackWriteIdx.intValue = (slot + 1) % MAX_LOCAL_CRACKS
                                val seq = crackSeq.intValue
                                crackEdge[slot] = seq % 4
                                crackAnchor[slot] = 0.14f + winterHashFloat(seq * 23, 19) * 0.72f
                                crackAge[slot] = 0f
                                crackDuration[slot] = 2.5f
                                crackRadiusMul[slot] = 0.78f + (seq % 3) * 0.12f
                                crackSeed[slot] = seq * 173 + 7
                                crackSeq.intValue++
                                ambientEdgeCrackCooldown.floatValue = 1.65f + winterHashFloat(seq * 31, 11) * 1.4f
                            }

                            // Polar bear entry/roar cracks on the nearest card BORDER edge (never center!)
                            if (controller.bearPhase != PolarBearPhase.WAITING) {
                                bearCrackCooldown.floatValue = (bearCrackCooldown.floatValue - step).coerceAtLeast(0f)
                                val bx = controller.bearX
                                val by = controller.bearY
                                if (bearCrackCooldown.floatValue <= 0f) {
                                    val slot = crackWriteIdx.intValue
                                    crackWriteIdx.intValue = (slot + 1) % MAX_LOCAL_CRACKS
                                    val dLeft = abs(bx)
                                    val dRight = abs(1f - bx)
                                    val dTop = abs(by)
                                    val dBot = abs(1f - by)
                                    val minD = minOf(dLeft, dRight, dTop, dBot)
                                    val edge = when (minD) {
                                        dLeft -> 0
                                        dRight -> 1
                                        dTop -> 2
                                        else -> 3
                                    }
                                    crackEdge[slot] = edge
                                    crackAnchor[slot] = if (edge <= 1) by.coerceIn(0.10f, 0.90f) else bx.coerceIn(0.10f, 0.90f)
                                    crackAge[slot] = 0f
                                    crackDuration[slot] = 2.4f
                                    crackRadiusMul[slot] = if (controller.bearPhase == PolarBearPhase.ROARING) 1.35f else 1.05f
                                    crackSeed[slot] = crackSeq.intValue * 193 + 17
                                    crackSeq.intValue++
                                    bearCrackCooldown.floatValue = 0.70f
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

                    // Border-edge-only fading glass cracks anchored on the outer ice rim (never center!)
                    val maxInwardPx = minOf(w * 0.13f, h * 0.15f)
                    for (c in 0 until MAX_LOCAL_CRACKS) {
                        val dur = crackDuration[c]
                        val age = crackAge[c]
                        if (age >= 0f && age < dur) {
                            drawBorderEdgeCrack(
                                edge = crackEdge[c],
                                anchorPos = crackAnchor[c],
                                w = w,
                                h = h,
                                maxInwardPx = maxInwardPx * crackRadiusMul[c],
                                seed = crackSeed[c],
                                lifeFrac = age / dur,
                                alpha = sceneAlpha * 0.92f
                            )
                        }
                    }

                    when (controller.currentScene) {
                        WinterSceneType.SKATERS -> drawControlledSkaters(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha)
                        WinterSceneType.KITE_KIDS -> drawControlledKiteKids(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.IGLOO_BUILDERS -> drawControlledIglooBuilders(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.ICE_FISHING -> drawControlledIceFishing(w, h, scaleUnit, controller, smoothTiltDeg, smoothStridePhase, elapsedSec, sceneAlpha, scratchPath)
                        WinterSceneType.PENGUIN_SQUAD -> drawControlledPenguinSquad(w, h, scaleUnit, controller, elapsedSec, sceneAlpha, scratchPath)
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
    for (idx in 0..2) {
        val app = ctrl.memberAppearances[idx]
        drawMemberTrail(idx, ctrl, w, h, alpha, bladeSeparationDp = 2.6f)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue
        val speed = hypot(ctrl.memberVx[idx], ctrl.memberVy[idx])
        val speedRatio = (speed / 0.14f).coerceIn(0.25f, 1f)

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.30f * alpha),
            topLeft = Offset(cx - 7.0f * s, cy - 1.2f * s),
            size = Size(14.0f * s, 3.0f * s)
        )

        rotate(degrees = smoothTiltDeg[idx] * 0.85f, pivot = Offset(cx, cy)) {
            drawDetailedSkater(
                cx = cx,
                cy = cy,
                s = s,
                coatPrimary = Color(app.coatPrimaryHex),
                coatShade = Color(app.coatShadeHex),
                hatColor = Color(app.hatHex),
                scarfColor = Color(app.scarfHex),
                skinColor = Color(app.skinHex),
                facingLeft = ctrl.memberFacingLeft[idx],
                stridePhase = smoothStridePhase[idx] + app.phaseOffset,
                alpha = alpha,
                pantsColor = Color(app.pantsHex),
                mittenColor = Color(app.mittenHex),
                coatStyle = app.coatStyle,
                hatStyle = app.hatStyle,
                heightScale = app.heightScale,
                widthScale = app.widthScale,
                speedRatio = if (ctrl.scareActive) 1f else speedRatio,
                stoppingFrac = ctrl.memberStopping[idx]
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(cx, cy - 23f * s * app.heightScale, s, elapsedSec, idx, alpha)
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
    val stringCol = Color.White.copy(alpha = 0.80f * alpha)
    val lift = ctrl.kiteLiftFrac
    val carryingInHand = !ctrl.scareActive && lift < 0.08f
    val kiteAirborne = !ctrl.scareActive && lift >= 0.08f

    for (i in 0..2) {
        val app = ctrl.memberAppearances[i]
        val kitePrimary = Color(app.kitePrimaryHex)
        val kiteSecondary = Color(app.kiteSecondaryHex)
        drawMemberTrail(i, ctrl, w, h, alpha * 0.85f, bladeSeparationDp = 2.2f, scratchPath = path)
        val kx = ctrl.memberX[i] * w
        val baseY = ctrl.memberY[i] * h
        if (kx < -38 * s || kx > w + 38 * s || baseY < -38 * s || baseY > h + 38 * s) continue
        val speed = hypot(ctrl.memberVx[i], ctrl.memberVy[i])
        val speedRatio = (speed / 0.14f).coerceIn(0f, 1f)
        val panicHop = if (ctrl.scareActive) abs(sin(elapsedSec * 13f + i * 1.7f)) * 2.2f * s else 0f
        val ky = baseY - panicHop

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.28f * alpha),
            topLeft = Offset(kx - 6.4f * s, baseY - 0.9f * s),
            size = Size(12.8f * s, 2.8f * s)
        )

        val dirSign = if (ctrl.memberFacingLeft[i]) -1f else 1f
        val armRaise = if (ctrl.scareActive) 0f else ctrl.kiteArmRaiseFrac

        if (kiteAirborne) {
            val windPxX = ctrl.kiteWindX * w * 0.34f * lift
            val windPxY = ctrl.kiteWindY * h * 0.45f * lift
            val swayX = sin(elapsedSec * (1.7f + i * 0.22f) + ctrl.kiteReleasePhase[i]) * 7.5f * s * lift
            val swayY = cos(elapsedSec * (1.4f + i * 0.18f) + ctrl.kiteReleasePhase[i]) * 3.8f * s * lift
            val handX = kx + dirSign * 5.2f * s * app.widthScale
            val handY = ky - (11.0f + 4.4f * armRaise) * s * app.heightScale
            val targetSkyX = (kx + windPxX + swayX).coerceIn(w * 0.08f, w * 0.92f)
            val targetSkyY = (ky - (16f + 36f * lift + (i % 2) * 8f) * s + windPxY + swayY).coerceIn(h * 0.12f, h * 0.56f)
            val kiteX = handX + (targetSkyX - handX) * lift
            val kiteY = handY + (targetSkyY - handY) * lift

            // Gently sagging curved kite string waving with wind gusts
            val sagX = (handX + kiteX) * 0.5f - windPxX * 0.18f
            val sagY = (handY + kiteY) * 0.5f + 6.5f * s * lift + sin(elapsedSec * 3.2f + i) * 1.4f * s
            path.reset()
            path.moveTo(handX, handY)
            path.quadraticTo(sagX, sagY, kiteX, kiteY + 4.5f * s)
            drawPath(path, stringCol, style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round))

            drawDetailedKite(
                cx = kiteX,
                cy = kiteY,
                s = s * (0.76f + 0.26f * lift),
                primary = kitePrimary,
                secondary = kiteSecondary,
                elapsedSec = elapsedSec,
                seed = i,
                alpha = alpha,
                path = path
            )
        }

        rotate(degrees = smoothTiltDeg[i] * 0.72f, pivot = Offset(kx, baseY)) {
            drawDetailedSkater(
                cx = kx,
                cy = ky,
                s = s * 0.96f,
                coatPrimary = Color(app.coatPrimaryHex),
                coatShade = Color(app.coatShadeHex),
                hatColor = Color(app.hatHex),
                scarfColor = Color(app.scarfHex),
                skinColor = Color(app.skinHex),
                facingLeft = ctrl.memberFacingLeft[i],
                stridePhase = smoothStridePhase[i] + app.phaseOffset,
                alpha = alpha,
                pantsColor = Color(app.pantsHex),
                mittenColor = Color(app.mittenHex),
                coatStyle = app.coatStyle,
                hatStyle = app.hatStyle,
                heightScale = app.heightScale,
                widthScale = app.widthScale,
                speedRatio = if (ctrl.scareActive) 1f else speedRatio,
                stoppingFrac = ctrl.memberStopping[i],
                armRaiseFrac = armRaise,
                headLookUpDeg = if (kiteAirborne) -14f * lift else 0f,
                carryingKiteColors = if (carryingInHand) (kitePrimary to kiteSecondary) else null,
                scratchPath = path
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(kx, ky - 22f * s * app.heightScale, s, elapsedSec, i, alpha)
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
    val p = (ctrl.sceneElapsedSec / ctrl.currentSceneDurationSec).coerceIn(0f, 1f)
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

    for (idx in 0..2) {
        val app = ctrl.memberAppearances[idx]
        drawMemberTrail(idx, ctrl, w, h, alpha * 0.78f, bladeSeparationDp = 2.1f, scratchPath = path)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue
        val scared = ctrl.shortSceneScared[idx]
        val carryCycle = (elapsedSec * 0.56f + idx * 0.37f) % 1f
        val celebrate = buildFrac >= 0.95f && !scared
        val hop = when {
            scared -> abs(sin(elapsedSec * 13f + idx)) * 2.2f * s
            celebrate -> abs(sin(elapsedSec * 4.2f + idx * 1.4f)) * 2.0f * s
            else -> 0f
        }
        val carryingBlock = !celebrate && !scared && carryCycle >= 0.5f
        val useSled = idx != 1
        val showSled = useSled && !celebrate && !scared
        val skaterS = s * 0.95f
        val speed = hypot(ctrl.memberVx[idx], ctrl.memberVy[idx])
        val speedRatio = (speed / 0.14f).coerceIn(0.15f, 1f)

        if (showSled) {
            val dir = if (ctrl.memberFacingLeft[idx]) -1f else 1f
            val sledCx = cx - dir * 16.0f * skaterS
            val sledCy = cy - hop * 0.15f
            val ropeToHand = Offset(
                cx - dir * 4.0f * skaterS * app.widthScale,
                cy - hop - 8.4f * skaterS * app.heightScale
            )
            drawDetailedIceSled(
                cx = sledCx,
                cy = sledCy,
                s = skaterS,
                facingLeft = ctrl.memberFacingLeft[idx],
                ropeToHand = ropeToHand,
                blockCount = if (carryingBlock) 2 else 1,
                alpha = alpha
            )
        }

        drawOval(Color(0xFF0A1E33).copy(alpha = 0.28f * alpha), Offset(cx - 6.2f * s, cy - 1.1f * s), Size(12.4f * s, 2.8f * s))
        rotate(degrees = smoothTiltDeg[idx] * 0.8f, pivot = Offset(cx, cy)) {
            drawDetailedSkater(
                cx = cx,
                cy = cy - hop,
                s = skaterS,
                coatPrimary = Color(app.coatPrimaryHex),
                coatShade = Color(app.coatShadeHex),
                hatColor = Color(app.hatHex),
                scarfColor = Color(app.scarfHex),
                skinColor = Color(app.skinHex),
                facingLeft = ctrl.memberFacingLeft[idx],
                stridePhase = smoothStridePhase[idx] + app.phaseOffset,
                alpha = alpha,
                pantsColor = Color(app.pantsHex),
                mittenColor = Color(app.mittenHex),
                coatStyle = app.coatStyle,
                hatStyle = app.hatStyle,
                heightScale = app.heightScale,
                widthScale = app.widthScale,
                speedRatio = if (scared) 1f else speedRatio,
                stoppingFrac = ctrl.memberStopping[idx],
                carryingIceBlock = !useSled && carryingBlock,
                pullingSled = showSled
            )
        }
        if (scared) {
            drawPanicBadge(cx, cy - hop - 22f * s * app.heightScale, s, elapsedSec, idx, alpha)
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
    val app = ctrl.memberAppearances[0]
    val holeCx = ctrl.fishingHoleX * w
    val holeCy = ctrl.fishingHoleY * h
    val side = ctrl.fishingSideSign
    val cutFrac = ctrl.fishingHoleCutFrac
    val phase = ctrl.fishingPhase

    // Circular ice hole expands realistically as the ice auger cuts it!
    val holeRx = 16.5f * s * cutFrac
    val holeRy = 7.4f * s * cutFrac
    val slideOffset = ((cutFrac - 0.55f) / 0.45f).coerceIn(0f, 1f) * 30f * s * side

    if (cutFrac > 0.02f) {
        drawDetailedFishingHole(
            cx = holeCx,
            cy = holeCy,
            rx = holeRx,
            ry = holeRy,
            slideOffsetX = slideOffset,
            elapsedSec = elapsedSec,
            alpha = alpha
        )
    }

    // Sparkling flying ice chips while cutting the circular hole with the auger!
    if (phase == FishingActivityPhase.CUTTING) {
        for (k in 0..9) {
            val a = k * (PI.toFloat() / 5f) + elapsedSec * 14f
            val r = (3f + ((k * 13) % 7) * 2.2f) * s * (0.4f + cutFrac * 0.6f)
            val sprayY = -abs(sin(elapsedSec * 18f + k)) * 7f * s
            drawCircle(
                color = (if (k % 2 == 0) Color.White else Color(0xFFB3E5FC)).copy(alpha = 0.88f * alpha),
                radius = (0.9f + (k % 3) * 0.45f) * s,
                center = Offset(holeCx + cos(a) * r, holeCy + sin(a) * r * 0.5f + sprayY)
            )
        }
    }

    val fisherCx = ctrl.memberX[0] * w
    val fisherCy = ctrl.memberY[0] * h
    val scared = ctrl.fisherScared
    val fishTugging = !scared && phase == FishingActivityPhase.CATCHING
    val unhooking = !scared && phase == FishingActivityPhase.UNHOOKING
    val storingFrac = if (!scared && phase == FishingActivityPhase.STORING) ctrl.fishingCatchProgress else -1f
    val carryingGear = !scared && (phase == FishingActivityPhase.ENTERING || phase == FishingActivityPhase.EXITING || phase == FishingActivityPhase.STANDING)
    val isCutting = !scared && phase == FishingActivityPhase.CUTTING

    // Placed equipment resting beside fisher on the ice (auger + fish-storage bucket)
    val bucketCx = fisherCx - side * 12.5f * s
    val bucketCy = fisherCy + 1.5f * s
    val augerCx = fisherCx - side * 20.5f * s
    val augerCy = fisherCy - 2.0f * s
    if (ctrl.fishingBucketPlaced) {
        drawDetailedFishBucket(
            cx = bucketCx,
            cy = bucketCy,
            s = s * 0.92f,
            caughtCount = ctrl.fishingCaughtCount,
            splashFrac = (ctrl.fishingBucketSplashTimer / 0.65f).coerceIn(0f, 1f),
            alpha = alpha
        )
    }
    if (ctrl.fishingAugerPlaced) {
        drawDetailedIceAuger(
            cx = augerCx,
            cy = augerCy,
            s = s * 0.92f,
            spinning = false,
            elapsedSec = elapsedSec,
            alpha = alpha
        )
    }

    drawMemberTrail(0, ctrl, w, h, alpha * 0.80f, bladeSeparationDp = 2.1f, scratchPath = path)

    if (fisherCx > -40 * s && fisherCx < w + 40 * s && fisherCy > -36 * s && fisherCy < h + 36 * s) {
        val hop = if (scared) abs(sin(elapsedSec * 13f)) * 2.2f * s else 0f
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.32f * alpha), Offset(fisherCx - 7.8f * s, fisherCy - 1.2f * s), Size(15.6f * s, 3.2f * s))

        if (scared) {
            rotate(degrees = smoothTiltDeg[0], pivot = Offset(fisherCx, fisherCy)) {
                drawDetailedSkater(
                    cx = fisherCx,
                    cy = fisherCy - hop,
                    s = s,
                    coatPrimary = Color(app.coatPrimaryHex),
                    coatShade = Color(app.coatShadeHex),
                    hatColor = Color(app.hatHex),
                    scarfColor = Color(app.scarfHex),
                    skinColor = Color(app.skinHex),
                    facingLeft = ctrl.memberFacingLeft[0],
                    stridePhase = smoothStridePhase[0],
                    alpha = alpha,
                    pantsColor = Color(app.pantsHex),
                    mittenColor = Color(app.mittenHex),
                    coatStyle = app.coatStyle,
                    hatStyle = app.hatStyle,
                    heightScale = app.heightScale,
                    widthScale = app.widthScale,
                    speedRatio = 1f
                )
            }
            drawPanicBadge(fisherCx, fisherCy - hop - 22f * s * app.heightScale, s, elapsedSec, 0, alpha)
        } else {
            val rodTip = drawDetailedIceFisher(
                cx = fisherCx,
                cy = fisherCy,
                s = s,
                facingLeft = ctrl.memberFacingLeft[0],
                fishTugging = fishTugging,
                elapsedSec = elapsedSec,
                alpha = alpha,
                path = path,
                coatColor = Color(app.coatPrimaryHex),
                coatShadeColor = Color(app.coatShadeHex),
                hatColor = Color(app.hatHex),
                scarfColor = Color(app.scarfHex),
                skinColor = Color(app.skinHex),
                sitFrac = ctrl.fishingSitFrac,
                isCuttingIce = isCutting,
                carryingGear = carryingGear,
                unhookingFish = unhooking,
                storingFishFrac = storingFrac,
                heightScale = app.heightScale,
                widthScale = app.widthScale,
                glidePhase = smoothStridePhase[0]
            )
            // Natural fishing line when rod is deployed over hole
            if (phase == FishingActivityPhase.FISHING || phase == FishingActivityPhase.CATCHING) {
                val waterTarget = if (fishTugging) {
                    val jumpP = ctrl.fishingCatchProgress
                    val arc = sin(jumpP * PI.toFloat())
                    Offset(holeCx, holeCy - (2.5f + arc * 19f) * s)
                } else {
                    Offset(holeCx + sin(elapsedSec * 1.9f) * 1.4f * s, holeCy)
                }
                drawLine(Color.White.copy(alpha = 0.82f * alpha), rodTip, waterTarget, 0.85.dp.toPx(), StrokeCap.Round)
            }
        }
    }

    // Splashing leaping fish during CATCHING phase
    if (fishTugging) {
        val jumpP = ctrl.fishingCatchProgress
        val arc = sin(jumpP * PI.toFloat())
        val fishX = holeCx + (fisherCx - holeCx) * (jumpP * 0.28f)
        val fishY = holeCy - (2.5f + arc * 19f) * s
        val tilt = -cos(jumpP * PI.toFloat()) * 42f
        drawDetailedFish(fishX, fishY, s * 1.05f, tilt, alpha, path)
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

    val lineStroke = 1.25.dp.toPx()
    drawLine(Color(0xFFEF5350).copy(alpha = 0.28f * alpha), Offset(rinkMidX, rinkTop), Offset(rinkMidX, rinkBot), lineStroke)
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.26f * alpha), radius = h * 0.13f, center = Offset(rinkMidX, rinkMidY), style = Stroke(lineStroke))
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.42f * alpha), radius = 2.4.dp.toPx(), center = Offset(rinkMidX, rinkMidY))
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.30f, rinkTop), Offset(w * 0.30f, rinkBot), lineStroke)
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.70f, rinkTop), Offset(w * 0.70f, rinkBot), lineStroke)

    val goalTop = h * 0.45f
    val goalBot = h * 0.67f
    val goalH = goalBot - goalTop
    val goalDepth = 11.5f * s
    val leftGoalX = w * 0.06f
    val rightGoalX = w * 0.94f - goalDepth

    drawDetailedHockeyGoal(leftGoalX, goalTop, goalDepth, goalH, isLeft = true, alpha = alpha)
    drawDetailedHockeyGoal(rightGoalX, goalTop, goalDepth, goalH, isLeft = false, alpha = alpha)

    val pillW = 46f * s
    val pillH = 7.4f * s
    val pillTop = h * 0.10f
    val isCelebrating = ctrl.hockeyPhase == HockeyMatchPhase.WIN_CELEBRATION && !ctrl.scareActive
    val isHuddle = ctrl.hockeyPhase == HockeyMatchPhase.TIE_HUDDLE && !ctrl.scareActive
    val winPulse = 0.7f + 0.3f * sin(elapsedSec * 7.5f)
    drawRoundRect(
        color = Color(0xFF0A1E33).copy(alpha = 0.44f * alpha),
        topLeft = Offset(rinkMidX - pillW * 0.5f, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
    )
    drawRoundRect(
        color = when {
            isCelebrating -> Color(0xFFFFD54F).copy(alpha = (0.72f + 0.28f * winPulse) * alpha)
            isHuddle -> Color(0xFFFFE082).copy(alpha = 0.70f * alpha)
            else -> Color.White.copy(alpha = 0.35f * alpha)
        },
        topLeft = Offset(rinkMidX - pillW * 0.5f, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
        style = Stroke(width = if (isCelebrating) 1.4.dp.toPx() else 0.7.dp.toPx())
    )
    val pipR = 1.65f * s
    val pipGap = 3.8f * s
    val pipY = pillTop + pillH * 0.5f
    for (r in 0 until 5) {
        val lit = r < ctrl.redScore.coerceAtMost(5)
        val pipColor = when {
            lit && isCelebrating && ctrl.hockeyWinnerTeam == 0 -> Color(0xFFFFD54F)
            lit -> Color(0xFFEF5350)
            else -> Color.White.copy(alpha = 0.18f)
        }
        drawCircle(
            color = pipColor.copy(alpha = (if (lit) 0.96f else 0.35f) * alpha),
            radius = if (lit && isCelebrating && ctrl.hockeyWinnerTeam == 0) pipR * (1.0f + 0.18f * winPulse) else pipR,
            center = Offset(rinkMidX - 4.2f * s - r * pipGap, pipY)
        )
    }
    drawLine(Color.White.copy(alpha = 0.65f * alpha), Offset(rinkMidX, pillTop + 1.5f * s), Offset(rinkMidX, pillTop + pillH - 1.5f * s), 0.9.dp.toPx(), StrokeCap.Round)
    for (b in 0 until 5) {
        val lit = b < ctrl.blueScore.coerceAtMost(5)
        val pipColor = when {
            lit && isCelebrating && ctrl.hockeyWinnerTeam == 1 -> Color(0xFFFFD54F)
            lit -> Color(0xFF42A5F5)
            else -> Color.White.copy(alpha = 0.18f)
        }
        drawCircle(
            color = pipColor.copy(alpha = (if (lit) 0.96f else 0.35f) * alpha),
            radius = if (lit && isCelebrating && ctrl.hockeyWinnerTeam == 1) pipR * (1.0f + 0.18f * winPulse) else pipR,
            center = Offset(rinkMidX + 4.2f * s + b * pipGap, pipY)
        )
    }

    // Subtle team-circle huddle rings on the ice when score is tied 4-4
    val redHuddleX = (if (ctrl.redAttacksRight) 0.34f else 0.66f) * w
    val blueHuddleX = (if (ctrl.redAttacksRight) 0.66f else 0.34f) * w
    val huddleCy = 0.55f * h
    if (isHuddle) {
        val ringPulse = 0.88f + 0.12f * sin(elapsedSec * 4.5f)
        val ringRx = w * 0.088f * ringPulse
        val ringRy = h * 0.125f * ringPulse
        drawOval(
            color = Color(0xFFEF5350).copy(alpha = 0.18f * alpha),
            topLeft = Offset(redHuddleX - ringRx, huddleCy - ringRy),
            size = Size(ringRx * 2f, ringRy * 2f)
        )
        drawOval(
            color = Color(0xFFEF5350).copy(alpha = 0.56f * alpha),
            topLeft = Offset(redHuddleX - ringRx, huddleCy - ringRy),
            size = Size(ringRx * 2f, ringRy * 2f),
            style = Stroke(width = 1.25.dp.toPx())
        )
        drawOval(
            color = Color(0xFF42A5F5).copy(alpha = 0.18f * alpha),
            topLeft = Offset(blueHuddleX - ringRx, huddleCy - ringRy),
            size = Size(ringRx * 2f, ringRy * 2f)
        )
        drawOval(
            color = Color(0xFF42A5F5).copy(alpha = 0.56f * alpha),
            topLeft = Offset(blueHuddleX - ringRx, huddleCy - ringRy),
            size = Size(ringRx * 2f, ringRy * 2f),
            style = Stroke(width = 1.25.dp.toPx())
        )
    }

    for (i in 0..5) {
        val tint = if (i < 3) Color(0xFFFFCDD2) else Color(0xFFBBDEFB)
        drawMemberTrail(i, ctrl, w, h, alpha * 0.80f, tint = tint, bladeSeparationDp = 2.1f, scratchPath = path)
    }

    val puckPxX = ctrl.puckX * w
    val puckPxY = ctrl.puckY * h
    drawCircle(Color.White.copy(alpha = 0.56f * alpha), radius = 3.5f * s, center = Offset(puckPxX, puckPxY))
    drawOval(Color(0xFF101820).copy(alpha = 0.96f * alpha), Offset(puckPxX - 2.3f * s, puckPxY - 1.4f * s), Size(4.6f * s, 2.8f * s))
    drawOval(Color.White.copy(alpha = 0.42f * alpha), Offset(puckPxX - 1.5f * s, puckPxY - 1.0f * s), Size(2.2f * s, 0.9f * s))

    for (i in 0..5) {
        val app = ctrl.memberAppearances[i]
        val cx = ctrl.memberX[i] * w
        val cy = ctrl.memberY[i] * h
        if (cx < -32 * s || cx > w + 32 * s || cy < -32 * s || cy > h + 32 * s) continue
        val isRed = i < 3
        val isWinner = isCelebrating && ((isRed && ctrl.hockeyWinnerTeam == 0) || (!isRed && ctrl.hockeyWinnerTeam == 1))
        val celebrateHop = if (isWinner) abs(sin(elapsedSec * 7.2f + i * 1.4f)) * 4.5f * s else 0f
        drawOval(Color(0xFF0A1E33).copy(alpha = (0.30f - celebrateHop / (25f * s)) * alpha), Offset(cx - 6.6f * s, cy - 1.1f * s), Size(13.2f * s, 2.8f * s))
        val teamPrimary = if (isRed) Color(0xFFE53935) else Color(0xFF1E88E5)
        val teamAccent = if (isRed) Color(0xFFFFEBEE) else Color(0xFFE3F2FD)
        rotate(degrees = if (isWinner) 0f else smoothTiltDeg[i] * 0.8f, pivot = Offset(cx, cy)) {
            drawDetailedHockeyPlayer(
                cx = cx,
                cy = cy - celebrateHop,
                s = s * 0.92f,
                teamPrimary = teamPrimary,
                teamAccent = teamAccent,
                facingLeft = ctrl.memberFacingLeft[i],
                stridePhase = if (isWinner || isHuddle) elapsedSec * (if (isWinner) 4.4f else 2.2f) + app.phaseOffset else smoothStridePhase[i] + app.phaseOffset,
                alpha = alpha,
                stoppingFrac = ctrl.memberStopping[i],
                heightScale = app.heightScale,
                widthScale = app.widthScale,
                celebrating = isWinner,
                inHuddle = isHuddle
            )
        }
        if (ctrl.scareActive) {
            drawPanicBadge(cx, cy - 21f * s * app.heightScale, s, elapsedSec, i, alpha)
        }
    }

    // Animated discussion bubbles floating over each team's 4-4 huddle circle
    if (isHuddle) {
        drawHuddleSpeechBubble(
            cx = redHuddleX,
            cy = huddleCy - h * 0.165f - 10f * s,
            s = s * 0.95f,
            teamColor = Color(0xFFE53935),
            elapsedSec = elapsedSec,
            seedOffset = 0f,
            alpha = alpha,
            path = path
        )
        drawHuddleSpeechBubble(
            cx = blueHuddleX,
            cy = huddleCy - h * 0.165f - 10f * s,
            s = s * 0.95f,
            teamColor = Color(0xFF1E88E5),
            elapsedSec = elapsedSec,
            seedOffset = 1.9f,
            alpha = alpha,
            path = path
        )
    }

    // Golden trophy & falling/bursting celebration confetti when a team achieves 5 points
    if (isCelebrating) {
        val winColor = if (ctrl.hockeyWinnerTeam == 0) Color(0xFFEF5350) else Color(0xFF42A5F5)
        val trophyY = h * 0.44f + sin(elapsedSec * 3.6f) * 2.5f * s
        drawDetailedTrophy(
            cx = rinkMidX,
            cy = trophyY,
            s = s * 1.15f,
            pulse = winPulse,
            alpha = alpha,
            path = path
        )
        for (k in 0..17) {
            val fall = ((elapsedSec * 0.34f + k * 0.137f) % 1f)
            val sway = sin(elapsedSec * 3.2f + k * 1.7f) * 14f * s
            val cxConf = w * (0.20f + (k * 37 % 60) / 100f) + sway
            val cyConf = h * (0.14f + fall * 0.68f)
            val cAlpha = (1f - abs(fall - 0.5f) * 1.7f).coerceIn(0f, 1f) * alpha
            val col = when (k % 3) {
                0 -> Color(0xFFFFD54F)
                1 -> winColor
                else -> Color.White
            }
            if (k % 2 == 0) {
                drawStarFlare(cxConf, cyConf, 2.5f * s, col, cAlpha, path)
            } else {
                drawCircle(col.copy(alpha = cAlpha), 1.45f * s, Offset(cxConf, cyConf))
            }
        }
    }

    if (ctrl.goalFlashTimer > 0f && !isCelebrating) {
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

private fun DrawScope.drawControlledPenguinSquad(
    w: Float,
    h: Float,
    s: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    alpha: Float,
    path: Path
) {
    val count = ctrl.penguinCount.coerceIn(2, 6)
    val cap = ctrl.trailCapacity

    // Draw subtle tiny waddle footprints behind each penguin instead of skate blades
    for (i in 0 until count) {
        val trailLen = ctrl.trailCount[i]
        val base = i * cap
        val oldest = (ctrl.trailHead[i] - trailLen + cap) % cap
        for (k in 0 until trailLen step 2) {
            val idx = (oldest + k) % cap
            val fx = ctrl.trailX[base + idx] * w
            val fy = ctrl.trailY[base + idx] * h
            val frac = (k + 1).toFloat() / trailLen.coerceAtLeast(1)
            val sideOffset = if ((k / 2) % 2 == 0) -2.0f * s else 2.0f * s
            drawOval(
                color = Color(0xFF0A1E33).copy(alpha = 0.14f * frac * alpha),
                topLeft = Offset(fx + sideOffset - 1.1f * s, fy - 0.7f * s),
                size = Size(2.2f * s, 1.4f * s)
            )
        }
    }

    // Draw penguins sorted back-to-front by Y so closer penguins overlap farther ones cleanly
    val order = IntArray(count) { it }
    for (a in 0 until count - 1) {
        for (b in a + 1 until count) {
            if (ctrl.memberY[order[b]] < ctrl.memberY[order[a]]) {
                val tmp = order[a]
                order[a] = order[b]
                order[b] = tmp
            }
        }
    }

    for (o in 0 until count) {
        val i = order[o]
        val px = ctrl.memberX[i] * w
        val py = ctrl.memberY[i] * h
        if (px < -30 * s || px > w + 30 * s || py < -30 * s || py > h + 30 * s) continue
        val speed = hypot(ctrl.memberVx[i], ctrl.memberVy[i])
        val isMoving = speed > 0.015f || ctrl.scareActive
        val isFlapping = ctrl.scareActive || ctrl.penguinPauseTimer[i] > 0.2f
        val scarfCol = if (ctrl.penguinHasScarf[i]) Color(ctrl.penguinScarfHex[i]) else null

        drawDetailedPenguin(
            cx = px,
            cy = py,
            s = s * 0.96f,
            facingLeft = ctrl.memberFacingLeft[i],
            waddlePhase = ctrl.penguinWaddlePhase[i] + if (ctrl.scareActive) elapsedSec * 12f else 0f,
            isMoving = isMoving,
            isFlapping = isFlapping,
            alpha = alpha,
            scarfColor = scarfCol,
            scaleMul = ctrl.penguinScale[i],
            path = path
        )
        if (ctrl.scareActive) {
            drawPanicBadge(px, py - 21f * s * ctrl.penguinScale[i], s, elapsedSec, i, alpha)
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
