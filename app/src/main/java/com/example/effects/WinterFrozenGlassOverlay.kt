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
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val WINTER_FREEZE_INTRO_SEC = 2.4f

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
 * Full-card frosted frozen-glass winter overlay with live, non-repeating randomized pixel-art scenes:
 * - Edge-to-center jagged freeze-over intro with glowing ice rim & cobweb corner cracks.
 * - Randomized order & positions across 5 scenes:
 *   1) Skaters gliding with fading trails
 *   2) Kite kids hopping with colorful kites
 *   3) 3 ice igloo builders stacking frosty bricks & celebrating with a glowing lantern
 *   4) Circular frozen-glass cut ice fishing hole & leaping fish
 *   5) 2-team × 3-player continuous 2-minute Ice Hockey match (with goals, puck physics & score pips)
 * - Random Polar Bear roaming from unpredictable edges/times that roars and scares EVERY active
 *   member so they panic with `!` markers and sprint off-screen.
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

    // Pre-allocated paths & speckle coords so Canvas.onDraw makes zero GC allocations
    val outerCardPath = remember { Path() }
    val innerCutPath = remember { Path() }
    val frostRingPath = remember { Path() }
    val specksX = remember { FloatArray(38) { winterHashFloat(it * 19 + 7, 1) } }
    val specksY = remember { FloatArray(38) { winterHashFloat(it * 31 + 11, 2) } }
    val specksSize = remember { FloatArray(38) { 0.8f + winterHashFloat(it * 43 + 3, 3) * 1.1f } }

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
                    val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceAtMost(0.06f)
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
    val animFrame = if (reduceMotion) 0 else ((elapsedSec * 6f).toInt() and 1)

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

            val px = (2.2.dp.toPx()).roundToInt().coerceAtLeast(2).toFloat()
            val cornerPx = 28.dp.toPx()

            outerCardPath.reset()
            outerCardPath.addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )

            val isFullyFrozen = freezeEased >= 0.985f
            val baseFrostAlpha = if (reduceTransparency) 0.56f else if (isDark) 0.62f else 0.54f
            val iceBaseTop = if (isDark) Color(0xFF4F7EA5) else Color(0xFF90C4E8)
            val iceBaseMid = if (isDark) Color(0xFF2E5475) else Color(0xFF5FA2CE)
            val iceBaseBot = if (isDark) Color(0xFF1F3D5C) else Color(0xFF4C8BB5)

            if (isFullyFrozen) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            iceBaseTop.copy(alpha = baseFrostAlpha),
                            iceBaseMid.copy(alpha = baseFrostAlpha * 0.94f),
                            iceBaseBot.copy(alpha = baseFrostAlpha * 0.98f)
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
                            iceBaseTop.copy(alpha = baseFrostAlpha * (0.5f + 0.5f * freezeEased)),
                            iceBaseMid.copy(alpha = baseFrostAlpha * 0.92f),
                            iceBaseBot.copy(alpha = baseFrostAlpha)
                        )
                    )
                )
                drawPath(
                    path = innerCutPath,
                    color = Color(0xFF81D4FA).copy(alpha = 0.55f * (1f - freezeEased * 0.2f)),
                    style = Stroke(width = 8.dp.toPx())
                )
                drawPath(
                    path = innerCutPath,
                    color = Color(0xFFE1F5FE).copy(alpha = 0.92f),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }

            clipPath(if (isFullyFrozen) outerCardPath else frostRingPath) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFB3E5FC).copy(alpha = 0.20f * freezeEased), Color.Transparent),
                        center = Offset(w * 0.20f, h * 0.22f),
                        radius = w * 0.34f
                    ),
                    radius = w * 0.34f,
                    center = Offset(w * 0.20f, h * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE1F5FE).copy(alpha = 0.16f * freezeEased), Color.Transparent),
                        center = Offset(w * 0.80f, h * 0.72f),
                        radius = w * 0.36f
                    ),
                    radius = w * 0.36f,
                    center = Offset(w * 0.80f, h * 0.72f)
                )

                drawSpiderwebIceCracks(w = w, h = h, alpha = freezeEased * 0.74f)

                // Smooth drifting frost sparkles
                for (i in specksX.indices) {
                    val driftX = (specksX[i] + elapsedSec * 0.014f * (if (i % 2 == 0) 1f else 0.65f)) % 1f
                    val driftY = (specksY[i] + elapsedSec * 0.018f * (if (i % 3 == 0) 1.1f else 0.7f)) % 1f
                    val twinkle = if (reduceMotion) 0.55f else 0.32f + 0.58f * abs(sin(elapsedSec * 2.2f + i))
                    val sz = px * specksSize[i] * 0.68f
                    drawRect(
                        color = (if (i % 4 == 0) Color(0xFF81D4FA) else Color.White)
                            .copy(alpha = twinkle * freezeEased * 0.85f),
                        topLeft = Offset(driftX * w, driftY * h),
                        size = Size(sz, sz)
                    )
                }

                if (!isLightQuality && freezeEased > 0.72f) {
                    val sceneAlpha = ((freezeEased - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    when (controller.currentScene) {
                        WinterSceneType.SKATERS -> drawControlledSkaters(w, h, px, controller, animFrame, elapsedSec, sceneAlpha)
                        WinterSceneType.KITE_KIDS -> drawControlledKiteKids(w, h, px, controller, elapsedSec, sceneAlpha)
                        WinterSceneType.IGLOO_BUILDERS -> drawControlledIglooBuilders(w, h, px, controller, elapsedSec, sceneAlpha)
                        WinterSceneType.ICE_FISHING -> drawControlledIceFishing(w, h, px, controller, elapsedSec, animFrame, sceneAlpha)
                        WinterSceneType.ICE_HOCKEY -> drawControlledIceHockey(w, h, px, controller, elapsedSec, animFrame, sceneAlpha)
                    }

                    // Random polar bear roaming & roaring scare event across ANY active scene
                    if (controller.bearPhase != PolarBearPhase.WAITING) {
                        drawPolarBearVisitor(w, h, px, controller, animFrame, sceneAlpha)
                    }
                }
            }

            // Crisp icy rim light along rounded card border
            drawRoundRect(
                color = Color(0xFFB3E5FC).copy(alpha = 0.72f * freezeEased),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = 2.0.dp.toPx())
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.48f * freezeEased),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = 0.9.dp.toPx())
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
                        .background(Color(0xFF0E1D2E).copy(alpha = 0.56f * freezeEased))
                        .border(0.8.dp, Color.White.copy(alpha = 0.55f * freezeEased), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Melt winter frost effect",
                        tint = Color.White.copy(alpha = 0.92f * freezeEased),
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
    val steps = 36
    for (i in 0 until steps) {
        val a = (i.toFloat() / steps) * (2f * PI.toFloat())
        val jag = 1f +
            0.10f * sin(a * 5f + 0.4f) +
            0.06f * cos(a * 9f - elapsedSec * 0.4f) +
            0.04f * sin(a * 13f)
        val px = cx + cos(a) * rx * jag
        val py = cy + sin(a) * ry * jag
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
}

private fun DrawScope.drawSpiderwebIceCracks(w: Float, h: Float, alpha: Float) {
    val whiteCrack = Color.White.copy(alpha = alpha * 0.62f)
    val iceCrack = Color(0xFFB3E5FC).copy(alpha = alpha * 0.45f)
    val strokeW = 1.dp.toPx()

    drawLine(whiteCrack, Offset(0f, h * 0.72f), Offset(w * 0.28f, h * 0.95f), strokeW)
    drawLine(whiteCrack, Offset(w * 0.08f, h * 0.92f), Offset(w * 0.20f, h * 0.64f), strokeW)
    drawLine(iceCrack, Offset(w * 0.13f, h * 0.84f), Offset(w * 0.14f, h * 0.60f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.06f, h * 0.78f), Offset(w * 0.22f, h * 0.86f), strokeW * 0.8f)

    drawLine(whiteCrack, Offset(w * 0.82f, 0f), Offset(w * 0.98f, h * 0.34f), strokeW)
    drawLine(iceCrack, Offset(w * 0.90f, h * 0.10f), Offset(w * 0.74f, h * 0.24f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.88f, h * 0.14f), Offset(w, h * 0.18f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.91f, h * 0.32f), strokeW * 0.7f)

    drawLine(iceCrack, Offset(0f, h * 0.26f), Offset(w * 0.16f, h * 0.10f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.08f, h * 0.18f), Offset(w * 0.12f, h * 0.34f), strokeW * 0.7f)
}

private fun DrawScope.drawMemberTrail(
    memberIdx: Int,
    ctrl: WinterSceneController,
    w: Float,
    h: Float,
    alpha: Float,
    tint: Color = Color(0xFFE1F5FE),
    bladeSeparationDp: Float = 2.1f
) {
    val count = ctrl.trailCount[memberIdx]
    if (count < 2) return
    val cap = ctrl.trailCapacity
    val base = memberIdx * cap
    val oldest = (ctrl.trailHead[memberIdx] - count + cap) % cap
    val halfSep = bladeSeparationDp.dp.toPx() * 0.5f
    val outerW = 1.45.dp.toPx()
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

        // Normal perpendicular vector creates 2 parallel skate-blade carve lines moving behind each member
        val nx = -dy / segLen
        val ny = dx / segLen
        val frac = (k + 1).toFloat() / count
        val segAlpha = frac * frac * alpha
        val shimmerWobble = sin(k * 0.9f + memberIdx * 1.4f) * (halfSep * 0.14f)
        val sep = halfSep + shimmerWobble

        val l0 = Offset(x0 + nx * sep, y0 + ny * sep)
        val l1 = Offset(x1 + nx * sep, y1 + ny * sep)
        val r0 = Offset(x0 - nx * sep, y0 - ny * sep)
        val r1 = Offset(x1 - nx * sep, y1 - ny * sep)

        // Outer frosty etched groove (both parallel blades)
        drawLine(color = tint.copy(alpha = 0.52f * segAlpha), start = l0, end = l1, strokeWidth = outerW)
        drawLine(color = tint.copy(alpha = 0.52f * segAlpha), start = r0, end = r1, strokeWidth = outerW)
        // Crisp bright ice blade core highlight (both parallel blades)
        drawLine(color = Color.White.copy(alpha = 0.86f * segAlpha), start = l0, end = l1, strokeWidth = coreW)
        drawLine(color = Color.White.copy(alpha = 0.86f * segAlpha), start = r0, end = r1, strokeWidth = coreW)

        lastPx = x1
        lastPy = y1
        hasLast = true
    }

    // Tiny glittering ice-shaving spray right behind the moving blades
    if (hasLast && hypot(ctrl.memberVx[memberIdx], ctrl.memberVy[memberIdx]) > 0.04f) {
        val spSize = 1.2.dp.toPx()
        val dirSign = if (ctrl.memberFacingLeft[memberIdx]) 1f else -1f
        val shimmer = 0.55f + 0.45f * sin(ctrl.totalElapsedSec * 16f + memberIdx * 2.2f)
        drawRect(
            color = Color.White.copy(alpha = 0.78f * shimmer * alpha),
            topLeft = Offset(lastPx + dirSign * 3.dp.toPx(), lastPy - 1.5.dp.toPx()),
            size = Size(spSize, spSize)
        )
        drawRect(
            color = tint.copy(alpha = 0.65f * (1f - shimmer * 0.4f) * alpha),
            topLeft = Offset(lastPx + dirSign * 5.dp.toPx(), lastPy + 0.6.dp.toPx()),
            size = Size(spSize * 0.9f, spSize * 0.9f)
        )
    }
}

private fun DrawScope.drawPanicMarkerIfScared(
    centerX: Float,
    headTopY: Float,
    px: Float,
    elapsedSec: Float,
    idx: Int,
    isScared: Boolean,
    alpha: Float
) {
    if (!isScared) return
    val bounce = abs(sin(elapsedSec * 14f + idx * 1.1f)) * 2.2f * px
    PixelArtSprites.panicExclamation.draw(
        scope = this,
        originX = centerX - 1.5f * px,
        originY = headTopY - 7.5f * px - bounce,
        pixelSize = px * 0.85f,
        alpha = alpha
    )
}

private fun DrawScope.drawControlledSkaters(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    animFrame: Int,
    elapsedSec: Float,
    alpha: Float
) {
    val sp = px * 1.18f
    for (idx in 0..2) {
        // 2 crisp parallel ice-blade carve lines moving behind every skater
        drawMemberTrail(idx, ctrl, w, h, alpha, bladeSeparationDp = 2.6f)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -16 * sp || cx > w + 16 * sp || cy < -16 * sp || cy > h + 16 * sp) continue
        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.32f * alpha),
            topLeft = Offset(cx - 5.2f * sp, cy - 1.0f * sp),
            size = Size(10.4f * sp, 2.5f * sp)
        )
        val pair = when (idx) {
            0 -> PixelArtSprites.miniSkaterCream
            1 -> PixelArtSprites.miniSkaterBlue
            else -> PixelArtSprites.miniSkaterBrown
        }
        // Long graceful glide hold instead of rapid walking leg flipping
        val glidePose = if (ctrl.scareActive) {
            ((elapsedSec * 13f).toInt() + idx) and 1
        } else {
            ((elapsedSec * 1.45f).toInt() + idx) and 1
        }
        val sprite = if (glidePose == 0) pair.first else pair.second
        val baseLean = if (ctrl.memberFacingLeft[idx]) -10f else 10f
        val carveSway = sin(elapsedSec * 2.3f + idx * 1.7f) * 3.5f
        val skateTilt = (baseLean + carveSway).coerceIn(-16f, 16f)
        val glideBob = sin(elapsedSec * 2.8f + idx * 1.4f) * 0.55f * sp
        rotate(degrees = skateTilt, pivot = Offset(cx, cy)) {
            sprite.draw(this, cx - 5 * sp, cy - 8 * sp + glideBob, sp, alpha = alpha, flipX = ctrl.memberFacingLeft[idx])
        }
        drawPanicMarkerIfScared(cx, cy - 8 * sp, px, elapsedSec, idx, ctrl.scareActive, alpha)
    }
}

private fun DrawScope.drawControlledKiteKids(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    alpha: Float
) {
    val sp = px * 1.12f
    val sprites = arrayOf(
        PixelArtSprites.miniKidCreamRed,
        PixelArtSprites.miniKidCreamBlue,
        PixelArtSprites.miniKidBrownGreen
    )
    val kites = arrayOf(
        PixelArtSprites.miniKiteRed,
        PixelArtSprites.miniKiteAmber,
        PixelArtSprites.miniKiteTeal
    )
    val stringCol = Color.White.copy(alpha = 0.78f * alpha)
    for (i in 0..2) {
        // Every moving member glides on 2 parallel skate lines across the frozen card
        drawMemberTrail(i, ctrl, w, h, alpha * 0.85f, bladeSeparationDp = 2.2f)
        val kx = ctrl.memberX[i] * w
        val baseY = ctrl.memberY[i] * h
        if (kx < -20 * sp || kx > w + 20 * sp || baseY < -20 * sp || baseY > h + 20 * sp) continue
        val glideBob = if (ctrl.scareActive) {
            abs(sin(elapsedSec * 14f + i * 1.7f)) * 1.8f * sp
        } else {
            sin(elapsedSec * 2.5f + i * 1.6f) * 0.55f * sp
        }
        val ky = baseY - glideBob

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.30f * alpha),
            topLeft = Offset(kx - 4.5f * sp, baseY + 0.6f * sp),
            size = Size(9.4f * sp, 2.4f * sp)
        )
        // Kites stream behind while fleeing or soar calmly overhead!
        if (!ctrl.scareActive) {
            val kiteX = kx + (if (ctrl.kiteEnterFromRight) 10 + i * 3 else -(14 + i * 3)) * sp + sin(elapsedSec * 2.4f + i) * 3f * sp
            val kiteY = (ky - 24 * sp).coerceAtLeast(h * 0.05f) + cos(elapsedSec * 2.1f + i) * 1.5f * sp
            drawLine(
                color = stringCol,
                start = Offset(kx + 2 * sp, ky - 2 * sp),
                end = Offset(kiteX + 3.5f * sp, kiteY + 3.5f * sp),
                strokeWidth = 1.1.dp.toPx()
            )
            kites[i].draw(this, kiteX, kiteY, sp * 0.92f, alpha = alpha)
        }
        val leanDeg = (ctrl.memberVx[i] * 55f).coerceIn(-12f, 12f)
        rotate(degrees = leanDeg, pivot = Offset(kx, baseY)) {
            sprites[i].draw(this, kx - 4 * sp, ky - 7 * sp, sp, alpha = alpha, flipX = ctrl.memberFacingLeft[i])
        }
        drawPanicMarkerIfScared(kx, ky - 7 * sp, px, elapsedSec, i, ctrl.scareActive, alpha)
    }
}

private fun DrawScope.drawControlledIglooBuilders(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    alpha: Float
) {
    val sp = px * 1.12f
    val iglooCx = ctrl.iglooX * w
    val iglooBaseY = ctrl.iglooY * h
    val iceWhite = Color(0xFFFFFFFF)
    val iceLight = Color(0xFFB3E5FC)
    val iceBlue = Color(0xFF4FC3F7)
    val iceOutline = Color(0xFF1F4E75)
    val doorDark = Color(0xFF0B1F36)

    val p = (ctrl.sceneElapsedSec / ctrl.currentScene.defaultDurationSec).coerceIn(0f, 1f)
    val buildFrac = ((p - 0.04f) / 0.62f).coerceIn(0f, 1f)
    val domeRadius = 11
    val totalRows = 8
    val visibleRows = (buildFrac * totalRows).toInt().coerceIn(0, totalRows)
    val partialRowFrac = (buildFrac * totalRows) - visibleRows

    drawOval(
        color = Color(0xFF0A1E33).copy(alpha = 0.28f * alpha),
        topLeft = Offset(iglooCx - 13 * px, iglooBaseY - 1.5f * px),
        size = Size(26 * px, 5.5f * px)
    )

    for (rowIdx in 0 until totalRows) {
        if (rowIdx > visibleRows) break
        val ry = iglooBaseY - (rowIdx + 1) * px * 1.35f
        val normY = (rowIdx + 0.5f) / totalRows
        val halfSpan = (domeRadius * sqrt((1f - normY * normY).coerceAtLeast(0f))).roundToInt()
        val bricksInRow = (halfSpan * 2).coerceAtLeast(1)
        val maxCol = if (rowIdx < visibleRows) bricksInRow else (bricksInRow * partialRowFrac).roundToInt()
        for (k in 0 until maxCol) {
            val dx = k - halfSpan
            val bx = iglooCx + dx * px
            val isEdge = k == 0 || k == bricksInRow - 1 || rowIdx == totalRows - 1
            val isMortar = (k + rowIdx % 2) % 3 == 0
            val col = when {
                isEdge -> iceOutline
                isMortar -> iceBlue
                dx < 0 -> iceWhite
                else -> iceLight
            }
            drawRect(col.copy(alpha = 0.94f * alpha), Offset(bx, ry), Size(px + 0.35f, px * 1.38f))
        }
    }

    if (buildFrac >= 0.45f) {
        val doorAlpha = ((buildFrac - 0.45f) / 0.25f).coerceIn(0f, 1f) * alpha
        val doorW = 5 * px
        val doorH = 4.6f * px
        drawRect(iceWhite.copy(alpha = 0.95f * doorAlpha), Offset(iglooCx - doorW * 0.65f, iglooBaseY - doorH - 0.8f * px), Size(doorW * 1.3f, doorH + 0.8f * px))
        drawRect((if (buildFrac >= 0.95f) Color(0xFFFFA000) else doorDark).copy(alpha = 0.90f * doorAlpha), Offset(iglooCx - doorW * 0.45f, iglooBaseY - doorH * 0.82f), Size(doorW * 0.9f, doorH * 0.85f))
        if (buildFrac >= 0.95f) {
            val flicker = 0.72f + 0.22f * sin(elapsedSec * 7f)
            drawCircle(Color(0xFFFFCA28).copy(alpha = 0.32f * flicker * doorAlpha), 7 * px, Offset(iglooCx, iglooBaseY - 2 * px))
        }
    }

    val sprites = arrayOf(
        PixelArtSprites.miniKidCreamRed,
        PixelArtSprites.miniKidCreamBlue,
        PixelArtSprites.miniKidBrownGreen
    )
    for (idx in 0..2) {
        drawMemberTrail(idx, ctrl, w, h, alpha * 0.78f, bladeSeparationDp = 2.0f)
        val cx = ctrl.memberX[idx] * w
        val cy = ctrl.memberY[idx] * h
        if (cx < -16 * sp || cx > w + 16 * sp || cy < -16 * sp || cy > h + 16 * sp) continue
        val scared = ctrl.shortSceneScared[idx]
        val carryCycle = (elapsedSec * 0.56f + idx * 0.37f) % 1f
        val celebrate = buildFrac >= 0.95f && !scared
        val glideBob = when {
            scared -> abs(sin(elapsedSec * 14f + idx)) * 1.8f * sp
            celebrate -> sin(elapsedSec * 3.8f + idx * 1.4f) * 1.0f * sp
            else -> sin(elapsedSec * 2.6f + idx) * 0.45f * sp
        }
        val by = cy - 8 * sp - glideBob
        val carryingBlock = !celebrate && !scared && carryCycle >= 0.5f

        drawOval(Color(0xFF0A1E33).copy(alpha = 0.30f * alpha), Offset(cx - 4.4f * sp, cy - 1.1f * sp), Size(9.0f * sp, 2.4f * sp))
        val leanDeg = (ctrl.memberVx[idx] * 55f).coerceIn(-12f, 12f)
        rotate(degrees = leanDeg, pivot = Offset(cx, cy)) {
            sprites[idx].draw(this, cx - 4 * sp, by, sp, alpha = alpha, flipX = ctrl.memberFacingLeft[idx])
            if (carryingBlock) {
                PixelArtSprites.iceBlockCarry.draw(this, cx - 3 * sp, by - 3.6f * sp, sp * 0.92f, alpha = alpha)
            }
        }
        drawPanicMarkerIfScared(cx, by, px, elapsedSec, idx, scared, alpha)
    }
}

private fun DrawScope.drawControlledIceFishing(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    animFrame: Int,
    alpha: Float
) {
    val sp = px * 1.15f
    val holeCx = ctrl.fishingHoleX * w
    val holeCy = ctrl.fishingHoleY * h
    val side = ctrl.fishingSideSign
    val p = (ctrl.sceneElapsedSec / ctrl.currentScene.defaultDurationSec).coerceIn(0f, 1f)
    val waterDark = Color(0xFF042238)
    val waterMid = Color(0xFF0277BD)
    val iceRim = Color(0xFFE1F5FE)

    val cutEase = (p / 0.22f).coerceIn(0f, 1f)
    val holeRx = (9.5f * cutEase).roundToInt()
    val holeRy = (4.5f * cutEase).roundToInt()
    val ripple = (elapsedSec * 3f).toInt() % 3

    if (holeRx >= 1 && holeRy >= 1) {
        val slideOffset = ((p - 0.12f) / 0.20f).coerceIn(0f, 1f) * 20 * px * side
        val lidCx = holeCx + slideOffset
        val lidCy = holeCy - 1.5f * px
        if (abs(slideOffset) > 2f) {
            drawOval(Color(0xFF0A1E33).copy(alpha = 0.30f * alpha), Offset(lidCx - 8 * px, lidCy - 2 * px), Size(16 * px, 6.5f * px))
            for (dy in -holeRy..holeRy) {
                for (dx in -holeRx..holeRx) {
                    val nd = (dx * dx) / (holeRx * holeRx + 0.1f) + (dy * dy) / (holeRy * holeRy + 0.1f)
                    if (nd <= 1.0f) {
                        drawRect(
                            color = (if (dy < 0) iceRim else Color(0xFF81D4FA)).copy(alpha = 0.88f * alpha),
                            topLeft = Offset(floor((lidCx + dx * px) / px) * px, floor((lidCy + dy * px) / px) * px),
                            size = Size(px + 0.3f, px + 0.3f)
                        )
                    }
                }
            }
        }

        for (dy in -holeRy..holeRy) {
            for (dx in -holeRx..holeRx) {
                val nd = (dx * dx) / (holeRx * holeRx + 0.1f) + (dy * dy) / (holeRy * holeRy + 0.1f)
                val sx = floor((holeCx + dx * px) / px) * px
                val sy = floor((holeCy + dy * px) / px) * px
                if (nd <= 0.78f) {
                    val isWave = (abs(dx) + ripple) % 4 == 0 && dy == 0
                    drawRect((if (isWave) waterMid else waterDark).copy(alpha = 0.92f * alpha), Offset(sx, sy), Size(px + 0.3f, px + 0.3f))
                } else if (nd <= 1.18f) {
                    drawRect((if (dy < 0) iceRim else Color(0xFFB3E5FC)).copy(alpha = 0.96f * alpha), Offset(sx, sy), Size(px + 0.3f, px + 0.3f))
                }
            }
        }
    }

    if (p in 0.02f..0.24f) {
        val sparkA = (1f - abs(p - 0.13f) / 0.11f).coerceIn(0f, 1f) * alpha
        for (k in 0..7) {
            val a = k * (PI.toFloat() / 4f) + elapsedSec * 5f
            drawRect(Color.White.copy(alpha = sparkA), Offset(holeCx + cos(a) * (holeRx + 2) * px, holeCy + sin(a) * (holeRy + 1.5f) * px), Size(px * 1.1f, px * 1.1f))
        }
    }

    val fisherCx = ctrl.memberX[0] * w
    val fisherCy = ctrl.memberY[0] * h
    val scared = ctrl.fisherScared
    val fishCycle = ((p - 0.36f) / 0.46f).coerceIn(0f, 1f)
    val fishJumping = !scared && p in 0.48f..0.82f

    drawMemberTrail(0, ctrl, w, h, alpha * 0.80f, bladeSeparationDp = 2.0f)

    if (fisherCx > -20 * sp && fisherCx < w + 20 * sp && fisherCy > -20 * sp && fisherCy < h + 20 * sp) {
        val hop = if (scared) abs(sin(elapsedSec * 14f)) * 1.8f * sp else 0f
        val drawX = fisherCx - 5.5f * sp
        val drawY = fisherCy - 9f * sp - hop
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.34f * alpha), Offset(drawX, fisherCy + 1.5f * sp), Size(11f * sp, 2.8f * sp))
        val sprite = if (scared) {
            PixelArtSprites.miniKidCreamRed
        } else if (fishJumping && animFrame == 1) {
            PixelArtSprites.iceFisherFrameB
        } else {
            PixelArtSprites.iceFisherFrameA
        }
        val leanDeg = if (scared || abs(ctrl.memberVx[0]) > 0.03f) {
            (ctrl.memberVx[0] * 48f).coerceIn(-12f, 12f)
        } else 0f
        rotate(degrees = leanDeg, pivot = Offset(fisherCx, fisherCy)) {
            sprite.draw(this, drawX, drawY, sp, alpha = alpha, flipX = ctrl.memberFacingLeft[0])
        }
        if (!scared && p in 0.22f..0.88f) {
            val rodTipX = if (side > 0f) drawX + 10.5f * sp else drawX + 0.5f * sp
            val rodTipY = drawY + (if (fishJumping && animFrame == 1) 3 else 7) * sp
            drawLine(Color.White.copy(alpha = 0.85f * alpha), Offset(rodTipX, rodTipY), Offset(holeCx, holeCy), 1.dp.toPx())
        }
        drawPanicMarkerIfScared(fisherCx, drawY, px, elapsedSec, 0, scared, alpha)
    }

    if (fishJumping) {
        val jumpP = ((fishCycle - 0.26f) / 0.74f).coerceIn(0f, 1f)
        val arc = sin(jumpP * PI.toFloat())
        PixelArtSprites.pixelFish.draw(this, holeCx - 3.5f * sp, holeCy - (2 + arc * 12) * sp, sp * 0.95f, alpha = alpha)
        val splashCol = Color(0xFF81D4FA).copy(alpha = (1f - jumpP) * 0.95f * alpha)
        drawRect(splashCol, Offset(holeCx - 5 * sp, holeCy - (2 + arc * 6) * sp), Size(px * 1.1f, px * 1.1f))
        drawRect(splashCol, Offset(holeCx + 5 * sp, holeCy - (2 + arc * 5) * sp), Size(px * 1.1f, px * 1.1f))
    }
}

private fun DrawScope.drawControlledIceHockey(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    elapsedSec: Float,
    animFrame: Int,
    alpha: Float
) {
    val sp = px * 1.05f
    val rinkTop = h * 0.24f
    val rinkBot = h * 0.86f
    val rinkMidX = w * 0.50f
    val rinkMidY = (rinkTop + rinkBot) * 0.5f

    // Crisp subtle ice-rink markings (center red line, faceoff circle, blue lines, goal creases)
    val lineStroke = 1.2.dp.toPx()
    drawLine(Color(0xFFEF5350).copy(alpha = 0.28f * alpha), Offset(rinkMidX, rinkTop), Offset(rinkMidX, rinkBot), lineStroke)
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.26f * alpha), radius = h * 0.13f, center = Offset(rinkMidX, rinkMidY), style = Stroke(lineStroke))
    drawCircle(Color(0xFFEF5350).copy(alpha = 0.40f * alpha), radius = 2.2.dp.toPx(), center = Offset(rinkMidX, rinkMidY))
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.30f, rinkTop), Offset(w * 0.30f, rinkBot), lineStroke)
    drawLine(Color(0xFF1E88E5).copy(alpha = 0.24f * alpha), Offset(w * 0.70f, rinkTop), Offset(w * 0.70f, rinkBot), lineStroke)

    // Left & right miniature hockey goal nets
    val goalTop = h * 0.45f
    val goalBot = h * 0.67f
    val goalH = goalBot - goalTop
    val goalDepth = 7 * px
    val leftGoalX = w * 0.06f
    val rightGoalX = w * 0.94f - goalDepth

    drawHockeyGoal(leftGoalX, goalTop, goalDepth, goalH, px, isLeft = true, alpha = alpha)
    drawHockeyGoal(rightGoalX, goalTop, goalDepth, goalH, px, isLeft = false, alpha = alpha)

    // Minimal pixel score pips at top-center (Team Red vs Team Blue)
    val pipSize = px * 1.1f
    val pipGap = px * 1.8f
    drawRect(Color(0xFF0A1E33).copy(alpha = 0.35f * alpha), Offset(rinkMidX - 13 * px, h * 0.11f), Size(26 * px, 3.8f * px))
    for (r in 0 until ctrl.redScore.coerceAtMost(5)) {
        drawRect(Color(0xFFEF5350).copy(alpha = 0.95f * alpha), Offset(rinkMidX - 3.5f * px - r * pipGap, h * 0.12f), Size(pipSize, pipSize * 1.4f))
    }
    drawRect(Color.White.copy(alpha = 0.85f * alpha), Offset(rinkMidX - 0.5f * px, h * 0.12f), Size(px * 0.8f, pipSize * 1.4f))
    for (b in 0 until ctrl.blueScore.coerceAtMost(5)) {
        drawRect(Color(0xFF42A5F5).copy(alpha = 0.95f * alpha), Offset(rinkMidX + 2.5f * px + b * pipGap, h * 0.12f), Size(pipSize, pipSize * 1.4f))
    }

    // 2-line parallel fading skate tracks behind all 6 hockey players
    for (i in 0..5) {
        val tint = if (i < 3) Color(0xFFFFCDD2) else Color(0xFFBBDEFB)
        drawMemberTrail(i, ctrl, w, h, alpha * 0.80f, tint = tint, bladeSeparationDp = 2.1f)
    }

    // Sliding black hockey puck with soft halo so it stays crisp against frosted glass
    val puckPxX = ctrl.puckX * w
    val puckPxY = ctrl.puckY * h
    drawCircle(Color.White.copy(alpha = 0.45f * alpha), radius = px * 2.0f, center = Offset(puckPxX, puckPxY))
    drawOval(Color(0xFF101820).copy(alpha = 0.96f * alpha), Offset(puckPxX - 1.5f * px, puckPxY - px), Size(3.0f * px, 2.0f * px))

    // Draw all 6 hockey players (0..2 = Team Red, 3..5 = Team Blue) with gliding skate lean
    for (i in 0..5) {
        val cx = ctrl.memberX[i] * w
        val cy = ctrl.memberY[i] * h
        if (cx < -16 * sp || cx > w + 16 * sp || cy < -16 * sp || cy > h + 16 * sp) continue
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.32f * alpha), Offset(cx - 5.0f * sp, cy - 1.0f * sp), Size(10.0f * sp, 2.5f * sp))
        val pair = if (i < 3) PixelArtSprites.hockeyRed else PixelArtSprites.hockeyBlue
        val glidePose = if (ctrl.scareActive) {
            ((elapsedSec * 14f).toInt() + i) and 1
        } else {
            ((elapsedSec * 1.9f).toInt() + i) and 1
        }
        val sprite = if (glidePose == 0) pair.first else pair.second
        val leanDeg = (ctrl.memberVx[i] * 48f).coerceIn(-14f, 14f)
        rotate(degrees = leanDeg, pivot = Offset(cx, cy)) {
            sprite.draw(this, cx - 5.2f * sp, cy - 8f * sp, sp, alpha = alpha, flipX = ctrl.memberFacingLeft[i])
        }
        drawPanicMarkerIfScared(cx, cy - 8f * sp, px, elapsedSec, i, ctrl.scareActive, alpha)
    }

    // Goal celebration sparkle burst (matches randomized attacking ends!)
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
            val r = (1f - flashFrac) * 24 * px + 4 * px
            drawRect(goalColor.copy(alpha = flashFrac * alpha), Offset(burstX + cos(a) * r, burstY + sin(a) * r), Size(px * 1.4f, px * 1.4f))
        }
    }
}

private fun DrawScope.drawHockeyGoal(
    x: Float,
    top: Float,
    depth: Float,
    height: Float,
    px: Float,
    isLeft: Boolean,
    alpha: Float
) {
    // Semi-translucent white net mesh
    drawRect(Color.White.copy(alpha = 0.22f * alpha), Offset(x, top), Size(depth, height))
    var ny = top + px * 2f
    while (ny < top + height) {
        drawLine(Color.White.copy(alpha = 0.38f * alpha), Offset(x, ny), Offset(x + depth, ny), 0.7.dp.toPx())
        ny += px * 2.2f
    }
    // Red steel goal posts
    val post = Color(0xFFE53935).copy(alpha = 0.90f * alpha)
    val postW = 1.8.dp.toPx()
    drawLine(post, Offset(x, top), Offset(x + depth, top), postW)
    drawLine(post, Offset(x, top + height), Offset(x + depth, top + height), postW)
    val backX = if (isLeft) x else x + depth
    drawLine(post, Offset(backX, top), Offset(backX, top + height), postW)
}

private fun DrawScope.drawPolarBearVisitor(
    w: Float,
    h: Float,
    px: Float,
    ctrl: WinterSceneController,
    animFrame: Int,
    alpha: Float
) {
    val sp = px * 1.25f
    val bx = ctrl.bearX * w
    val by = ctrl.bearY * h
    if (bx < -28 * sp || bx > w + 28 * sp || by < -20 * sp || by > h + 20 * sp) return

    // Expanding icy roar shockwave ring when the polar bear scares everyone!
    if (ctrl.bearPhase == PolarBearPhase.ROARING || ctrl.scarePulseRadius < 0.75f) {
        val pulseR = ctrl.scarePulseRadius * minOf(w, h) * 0.72f
        if (pulseR > 4f) {
            val ringAlpha = ((1f - ctrl.scarePulseRadius / 1.0f).coerceIn(0f, 1f)) * 0.75f * alpha
            drawCircle(Color(0xFFE1F5FE).copy(alpha = ringAlpha), radius = pulseR, center = Offset(bx, by), style = Stroke(2.4.dp.toPx()))
            drawCircle(Color(0xFFFF8A80).copy(alpha = ringAlpha * 0.65f), radius = pulseR * 0.78f, center = Offset(bx, by), style = Stroke(1.4.dp.toPx()))
        }
    }

    drawOval(
        color = Color(0xFF0A1E33).copy(alpha = 0.40f * alpha),
        topLeft = Offset(bx - 11 * sp, by + 3.2f * sp),
        size = Size(22 * sp, 4.6f * sp)
    )

    val bearSprite = when {
        ctrl.bearPhase == PolarBearPhase.ROARING -> PixelArtSprites.polarBearRoar
        animFrame == 0 -> PixelArtSprites.polarBearWalkA
        else -> PixelArtSprites.polarBearWalkB
    }
    bearSprite.draw(
        scope = this,
        originX = bx - 10 * sp,
        originY = by - 5.5f * sp,
        pixelSize = sp,
        alpha = alpha,
        flipX = ctrl.bearFacingLeft
    )
}

private fun winterHashFloat(seed: Int, salt: Int): Float {
    var v = seed xor (salt * 0x45d9f3b)
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = (v ushr 16) xor v
    return ((v and 0x7FFFFFFF) % 10000) / 10000f
}
