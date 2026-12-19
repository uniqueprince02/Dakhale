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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WINTER_FREEZE_INTRO_SEC = 2.4f
private const val WINTER_ACT_DURATION_SEC = 7.5f
private const val WINTER_TOTAL_CYCLE_SEC = WINTER_ACT_DURATION_SEC * 4f // 30s: Skaters -> Kite Kids -> Igloo Builders -> Ice Fishing

/**
 * Helper applied to the Home card content underneath the frozen winter glass pane so it appears
 * frosted and slightly blurred through the ice — exact visual feel of the reference clip.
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
 * Full-card frosted frozen-glass winter overlay modeled directly on the reference video:
 * 1) Edge-to-center jagged freeze-over intro with glowing white-blue crystalline rim & cobweb cracks.
 * 2) Act 1: 3 tiny 3/4-view pixel ice skaters carving sweeping curved white tracks across the frozen glass.
 * 3) Act 2: 3 tiny 3/4-view pixel kids sliding across the ice flying colorful kites on long diagonal strings.
 * 4) Act 3: A circular frozen glass ice hole is cut open, sliding the cut lid aside while a pixel fisher
 *           drops a line into the shimmering dark water and lands a leaping pixel fish.
 * Never blocks card touches outside the tiny optional top-right dismiss button.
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
    var elapsedSec by remember { mutableFloatStateOf(if (reduceMotion) WINTER_FREEZE_INTRO_SEC + 3.2f else 0f) }

    // Pre-allocated paths & speckle coords so Canvas.onDraw makes zero GC allocations
    val outerCardPath = remember { Path() }
    val innerCutPath = remember { Path() }
    val frostRingPath = remember { Path() }
    val skateTrailPath = remember { Path() }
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
                        elapsedSec += accumStep
                        accumStep = 0f
                        val rawFreeze = (elapsedSec / WINTER_FREEZE_INTRO_SEC).coerceIn(0f, 1f)
                        val eased = 1f - (1f - rawFreeze) * (1f - rawFreeze)
                        onFreezeProgressChanged((eased * (1f - dismissProgress.value)).coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    // Trigger smooth melt-out animation when user taps ×
    val pendingMelt = remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(pendingMelt.value) {
        if (pendingMelt.value) {
            dismissProgress.animateTo(1f, tween(durationMillis = 520, easing = LinearEasing))
            onFreezeProgressChanged(0f)
            onDismiss()
        }
    }

    val rawIntro = if (reduceMotion) 1f else (elapsedSec / WINTER_FREEZE_INTRO_SEC).coerceIn(0f, 1f)
    val freezeEased = (1f - (1f - rawIntro) * (1f - rawIntro)) * (1f - dismissProgress.value)
    val animFrame = if (reduceMotion) 0 else ((elapsedSec * 5f).toInt() and 1)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f || freezeEased <= 0.005f) return@Canvas

            val px = (2.2.dp.toPx()).roundToInt().coerceAtLeast(2).toFloat()
            val cornerPx = 28.dp.toPx()

            // Outer rounded-rect card boundary
            outerCardPath.reset()
            outerCardPath.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )

            // Phase 1: Edge-to-center jagged freezing ring (matches video 00:01–00:04!)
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
                // Organic shrinking jagged center opening as frost creeps inward from all 4 edges
                val openFrac = (1f - freezeEased).coerceIn(0f, 1f)
                val cx = w * 0.5f
                val cy = h * 0.5f
                val rx = w * 0.46f * openFrac
                val ry = h * 0.44f * openFrac
                buildJaggedIceOpening(innerCutPath, cx, cy, rx, ry, elapsedSec)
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
                // Bright crystalline glowing frost rim right along the freezing wave front!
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

            // Clip inner frozen ice details cleanly to the frosted glass sheet
            clipPath(if (isFullyFrozen) outerCardPath else frostRingPath) {
                // Soft cloudy frosted-glass blooms for depth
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

                // Delicate spiderweb corner ice cracks (matching video corners!)
                drawSpiderwebIceCracks(w = w, h = h, alpha = freezeEased * 0.74f)

                // Silky-smooth drifting frosty micro-sparkles across the frozen surface
                for (i in specksX.indices) {
                    val driftX = (specksX[i] + elapsedSec * 0.014f * (if (i % 2 == 0) 1f else 0.65f)) % 1f
                    val driftY = (specksY[i] + elapsedSec * 0.018f * (if (i % 3 == 0) 1.1f else 0.7f)) % 1f
                    val sx = driftX * w
                    val sy = driftY * h
                    val twinkle = if (reduceMotion) 0.55f else 0.32f + 0.58f * abs(sin(elapsedSec * 2.2f + i))
                    val sz = px * specksSize[i] * 0.68f
                    drawRect(
                        color = (if (i % 4 == 0) Color(0xFF81D4FA) else Color(0xFFFFFFFF))
                            .copy(alpha = twinkle * freezeEased * 0.85f),
                        topLeft = Offset(sx, sy),
                        size = Size(sz, sz)
                    )
                }

                // Multi-act miniature pixel-art scenes on the frozen glass once mostly frozen
                if (!isLightQuality && freezeEased > 0.72f) {
                    val sceneAlpha = ((freezeEased - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    val sceneTime = if (reduceMotion) {
                        3.2f
                    } else {
                        ((elapsedSec - WINTER_FREEZE_INTRO_SEC).coerceAtLeast(0f)) % WINTER_TOTAL_CYCLE_SEC
                    }
                    when {
                        sceneTime < WINTER_ACT_DURATION_SEC -> {
                            drawFrozenActSkaters(
                                w = w,
                                h = h,
                                px = px,
                                actProgress = (sceneTime / WINTER_ACT_DURATION_SEC).coerceIn(0f, 1f),
                                animFrame = animFrame,
                                alpha = sceneAlpha,
                                trailPath = skateTrailPath
                            )
                        }
                        sceneTime < WINTER_ACT_DURATION_SEC * 2f -> {
                            val actP = ((sceneTime - WINTER_ACT_DURATION_SEC) / WINTER_ACT_DURATION_SEC).coerceIn(0f, 1f)
                            drawFrozenActKiteKids(
                                w = w,
                                h = h,
                                px = px,
                                actProgress = actP,
                                elapsedSec = elapsedSec,
                                alpha = sceneAlpha
                            )
                        }
                        sceneTime < WINTER_ACT_DURATION_SEC * 3f -> {
                            val actP = ((sceneTime - WINTER_ACT_DURATION_SEC * 2f) / WINTER_ACT_DURATION_SEC).coerceIn(0f, 1f)
                            drawFrozenActIglooBuilders(
                                w = w,
                                h = h,
                                px = px,
                                actProgress = actP,
                                elapsedSec = elapsedSec,
                                alpha = sceneAlpha
                            )
                        }
                        else -> {
                            val actP = ((sceneTime - WINTER_ACT_DURATION_SEC * 3f) / WINTER_ACT_DURATION_SEC).coerceIn(0f, 1f)
                            drawFrozenActIceFishing(
                                w = w,
                                h = h,
                                px = px,
                                actProgress = actP,
                                elapsedSec = elapsedSec,
                                animFrame = animFrame,
                                alpha = sceneAlpha
                            )
                        }
                    }
                }
            }

            // Crisp frosted icy rim light along rounded card border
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

        // Tiny sleek frosted × button matching the reference video (48.dp touch target)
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

    // Bottom-left spiderweb fractures
    val blX = w * 0.08f
    val blY = h * 0.92f
    drawLine(whiteCrack, Offset(0f, h * 0.72f), Offset(w * 0.28f, h * 0.95f), strokeW)
    drawLine(whiteCrack, Offset(blX, blY), Offset(w * 0.20f, h * 0.64f), strokeW)
    drawLine(iceCrack, Offset(blX + w * 0.05f, blY - h * 0.08f), Offset(w * 0.14f, h * 0.60f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.06f, h * 0.78f), Offset(w * 0.22f, h * 0.86f), strokeW * 0.8f)

    // Top-right delicate cobweb ice fractures
    drawLine(whiteCrack, Offset(w * 0.82f, 0f), Offset(w * 0.98f, h * 0.34f), strokeW)
    drawLine(iceCrack, Offset(w * 0.90f, h * 0.10f), Offset(w * 0.74f, h * 0.24f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.88f, h * 0.14f), Offset(w, h * 0.18f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.91f, h * 0.32f), strokeW * 0.7f)

    // Top-left subtle hairline crack
    drawLine(iceCrack, Offset(0f, h * 0.26f), Offset(w * 0.16f, h * 0.10f), strokeW * 0.8f)
    drawLine(iceCrack, Offset(w * 0.08f, h * 0.18f), Offset(w * 0.12f, h * 0.34f), strokeW * 0.7f)
}

private fun DrawScope.drawFrozenActSkaters(
    w: Float,
    h: Float,
    px: Float,
    actProgress: Float,
    animFrame: Int,
    alpha: Float,
    trailPath: Path
) {
    val sp = px * 1.15f
    val trailLength = 0.28f // trail glides behind skater and smoothly clears once skater exits
    val travelSpan = 1f + trailLength
    val headU = actProgress * travelSpan

    // 3 sweeping curved figure-8 / crossing paths across the entire frozen glass pane
    for (idx in 0..2) {
        val stagger = idx * 0.05f
        val localHead = (headU - stagger).coerceIn(0f, travelSpan)
        val localTail = (localHead - trailLength).coerceIn(0f, 1f)
        val clampedHead = localHead.coerceIn(0f, 1f)

        if (clampedHead > localTail + 0.01f) {
            val segments = 32
            for (s in 0 until segments) {
                val frac0 = s.toFloat() / segments
                val frac1 = (s + 1).toFloat() / segments
                val u0 = localTail + (clampedHead - localTail) * frac0
                val u1 = localTail + (clampedHead - localTail) * frac1
                val (x0, y0) = skaterCurvePoint(idx, u0, w, h)
                val (x1, y1) = skaterCurvePoint(idx, u1, w, h)
                // Smoothly fade from 0 at tail to crisp bright white right behind the blades!
                val segAlpha = (frac1 * frac1) * alpha
                drawLine(
                    color = Color(0xFFE1F5FE).copy(alpha = 0.65f * segAlpha),
                    start = Offset(x0, y0),
                    end = Offset(x1, y1),
                    strokeWidth = 2.4.dp.toPx()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.90f * segAlpha),
                    start = Offset(x0, y0),
                    end = Offset(x1, y1),
                    strokeWidth = 1.0.dp.toPx()
                )
            }
        }

        if (localHead in 0.01f..1.0f) {
            val (headX, headY) = skaterCurvePoint(idx, clampedHead, w, h)
            val (prevX, _) = skaterCurvePoint(idx, (clampedHead - 0.02f).coerceAtLeast(0f), w, h)
            val edgeFade = when {
                localHead < 0.06f -> localHead / 0.06f
                localHead > 0.94f -> (1f - localHead) / 0.06f
                else -> 1f
            }.coerceIn(0f, 1f)
            val drawX = headX - 4 * sp
            val drawY = headY - 7 * sp
            val facingLeft = headX < prevX

            // Soft ice contact shadow right under skates
            drawOval(
                color = Color(0xFF0A1E33).copy(alpha = 0.34f * alpha * edgeFade),
                topLeft = Offset(headX - 4.5f * sp, headY - 1.2f * sp),
                size = Size(9f * sp, 2.8f * sp)
            )
            val pair = when (idx) {
                0 -> PixelArtSprites.miniSkaterCream
                1 -> PixelArtSprites.miniSkaterBlue
                else -> PixelArtSprites.miniSkaterBrown
            }
            val sprite = if ((animFrame + idx) % 2 == 0) pair.first else pair.second
            sprite.draw(this, drawX, drawY, sp, alpha = alpha * edgeFade, flipX = facingLeft)
        }
    }
}

private fun DrawScope.drawFrozenActIglooBuilders(
    w: Float,
    h: Float,
    px: Float,
    actProgress: Float,
    elapsedSec: Float,
    alpha: Float
) {
    val sp = px * 1.12f
    val iglooCx = w * 0.50f
    val iglooBaseY = h * 0.78f
    val iceWhite = Color(0xFFFFFFFF)
    val iceLight = Color(0xFFB3E5FC)
    val iceBlue = Color(0xFF4FC3F7)
    val iceOutline = Color(0xFF1F4E75)
    val doorDark = Color(0xFF0B1F36)

    // Fade in at start and fade gently out at end
    val sceneFade = when {
        actProgress < 0.08f -> actProgress / 0.08f
        actProgress > 0.92f -> (1f - actProgress) / 0.08f
        else -> 1f
    }.coerceIn(0f, 1f) * alpha
    if (sceneFade <= 0.02f) return

    // Brick-by-brick dome build progress (0 -> 1 over first 70% of act)
    val buildFrac = ((actProgress - 0.06f) / 0.64f).coerceIn(0f, 1f)
    val domeRadius = 11
    val totalRows = 8
    val visibleRows = (buildFrac * totalRows).toInt().coerceIn(0, totalRows)
    val partialRowFrac = (buildFrac * totalRows) - visibleRows

    // Soft snow shadow beneath igloo footprint
    drawOval(
        color = Color(0xFF0A1E33).copy(alpha = 0.28f * sceneFade),
        topLeft = Offset(iglooCx - 13 * px, iglooBaseY - 1.5f * px),
        size = Size(26 * px, 5.5f * px)
    )

    // Draw stacked icy pixel bricks row by row from ground up
    for (rowIdx in 0 until totalRows) {
        if (rowIdx > visibleRows) break
        val ry = iglooBaseY - (rowIdx + 1) * px * 1.35f
        val normY = (rowIdx + 0.5f) / totalRows
        val halfSpan = (domeRadius * kotlin.math.sqrt((1f - normY * normY).coerceAtLeast(0f))).roundToInt()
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
            drawRect(
                color = col.copy(alpha = 0.94f * sceneFade),
                topLeft = Offset(bx, ry),
                size = Size(px + 0.35f, px * 1.38f)
            )
        }
    }

    // Arched igloo entrance doorway + warm glowing amber lantern once built!
    if (buildFrac >= 0.45f) {
        val doorAlpha = ((buildFrac - 0.45f) / 0.25f).coerceIn(0f, 1f) * sceneFade
        val doorW = 5 * px
        val doorH = 4.6f * px
        val lanternGlow = if (buildFrac >= 0.95f) Color(0xFFFFCA28) else doorDark
        drawRect(
            color = iceWhite.copy(alpha = 0.95f * doorAlpha),
            topLeft = Offset(iglooCx - doorW * 0.65f, iglooBaseY - doorH - 0.8f * px),
            size = Size(doorW * 1.3f, doorH + 0.8f * px)
        )
        drawRect(
            color = (if (buildFrac >= 0.95f) Color(0xFFFFA000) else doorDark).copy(alpha = 0.90f * doorAlpha),
            topLeft = Offset(iglooCx - doorW * 0.45f, iglooBaseY - doorH * 0.82f),
            size = Size(doorW * 0.9f, doorH * 0.85f)
        )
        if (buildFrac >= 0.95f) {
            val flicker = 0.72f + 0.22f * sin(elapsedSec * 7f)
            drawCircle(
                color = lanternGlow.copy(alpha = 0.32f * flicker * doorAlpha),
                radius = 7 * px,
                center = Offset(iglooCx, iglooBaseY - 2 * px)
            )
        }
    }

    // 3 tiny pixel builders carrying ice blocks back & forth, then hopping happily when done!
    val builders = arrayOf(
        Triple(PixelArtSprites.miniKidCreamRed, -1f, 0.24f),
        Triple(PixelArtSprites.miniKidCreamBlue, 1f, 0.22f),
        Triple(PixelArtSprites.miniKidBrownGreen, -1f, 0.35f)
    )
    builders.forEachIndexed { idx, (sprite, side, distFrac) ->
        val celebrate = buildFrac >= 0.95f
        val carryCycle = (elapsedSec * 0.65f + idx * 0.37f) % 1f
        val walkOffset = if (celebrate) {
            distFrac * 0.72f * w
        } else {
            val ping = if (carryCycle < 0.5f) carryCycle * 2f else (1f - carryCycle) * 2f
            (0.11f + ping * (distFrac - 0.08f)) * w
        }
        val bx = iglooCx + side * walkOffset - 4 * sp
        val hop = if (celebrate) abs(sin(elapsedSec * 7.5f + idx * 1.4f)) * 2.6f * sp else abs(sin(elapsedSec * 8f + idx)) * 0.8f * sp
        val by = iglooBaseY - 8 * sp - hop
        val carryingBlock = !celebrate && carryCycle >= 0.5f

        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.32f * sceneFade),
            topLeft = Offset(bx, iglooBaseY - 1.2f * sp),
            size = Size(8.5f * sp, 2.5f * sp)
        )
        sprite.draw(this, bx, by, sp, alpha = sceneFade, flipX = (side > 0f && !carryingBlock) || (side < 0f && carryingBlock))
        if (carryingBlock) {
            PixelArtSprites.iceBlockCarry.draw(this, bx + 1 * sp, by - 3.6f * sp, sp * 0.92f, alpha = sceneFade)
        }
    }
}

private fun skaterCurvePoint(idx: Int, u: Float, w: Float, h: Float): Pair<Float, Float> {
    return when (idx) {
        0 -> {
            // Sweeping left-to-right arc looping up across the center
            val x = -0.06f * w + u * 1.14f * w
            val y = h * (0.64f - 0.24f * sin(u * PI.toFloat()) + 0.08f * sin(u * 2.4f * PI.toFloat()))
            x to y
        }
        1 -> {
            // Counter-curving right-to-left sweeping arc crossing skater 0
            val x = 1.06f * w - u * 1.14f * w
            val y = h * (0.46f + 0.26f * sin(u * PI.toFloat() + 0.35f))
            x to y
        }
        else -> {
            // Playful bottom-left figure-S arc
            val x = -0.08f * w + u * 1.18f * w
            val y = h * (0.78f - 0.30f * sin(u * 1.6f * PI.toFloat() - 0.2f))
            x to y
        }
    }
}

private fun DrawScope.drawFrozenActKiteKids(
    w: Float,
    h: Float,
    px: Float,
    actProgress: Float,
    elapsedSec: Float,
    alpha: Float
) {
    val sp = px * 1.12f
    // Enter from right corner, playfully drift across frozen glass, then run off right (video 00:05–00:28!)
    val groupX = when {
        actProgress < 0.25f -> w * (1.06f - (actProgress / 0.25f) * 0.44f)
        actProgress < 0.72f -> w * (0.62f - ((actProgress - 0.25f) / 0.47f) * 0.28f)
        else -> w * (0.34f + ((actProgress - 0.72f) / 0.28f) * 0.76f)
    }
    val edgeFade = when {
        actProgress < 0.10f -> actProgress / 0.10f
        actProgress > 0.90f -> (1f - actProgress) / 0.10f
        else -> 1f
    }.coerceIn(0f, 1f) * alpha

    if (edgeFade <= 0.02f) return

    val kidOffsets = arrayOf(
        Triple(0f, h * 0.66f, PixelArtSprites.miniKidCreamRed),
        Triple(w * 0.12f, h * 0.73f, PixelArtSprites.miniKidCreamBlue),
        Triple(w * 0.23f, h * 0.62f, PixelArtSprites.miniKidBrownGreen)
    )
    val kites = arrayOf(
        PixelArtSprites.miniKiteRed,
        PixelArtSprites.miniKiteAmber,
        PixelArtSprites.miniKiteTeal
    )

    val stringCol = Color.White.copy(alpha = 0.80f * edgeFade)
    kidOffsets.forEachIndexed { i, (dx, baseY, sprite) ->
        val hop = abs(sin(elapsedSec * 6.5f + i * 1.7f)) * 1.6f * sp
        val kx = groupX + dx
        val ky = baseY - hop

        // Ice shadow under boots
        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.32f * edgeFade),
            topLeft = Offset(kx - 1 * sp, baseY + 7 * sp),
            size = Size(10f * sp, 2.8f * sp)
        )

        // Kite soaring diagonally upward on a long crisp white string!
        val kiteX = kx + (12 + i * 4) * sp + sin(elapsedSec * 2.4f + i) * 3f * sp
        val kiteY = (ky - 24 * sp).coerceAtLeast(h * 0.05f) + cos(elapsedSec * 2.1f + i) * 1.5f * sp
        drawLine(
            color = stringCol,
            start = Offset(kx + 6 * sp, ky + 3 * sp),
            end = Offset(kiteX + 3.5f * sp, kiteY + 3.5f * sp),
            strokeWidth = 1.1.dp.toPx()
        )
        kites[i].draw(this, kiteX, kiteY, sp * 0.92f, alpha = edgeFade)
        sprite.draw(this, kx, ky, sp, alpha = edgeFade)
    }
}

private fun DrawScope.drawFrozenActIceFishing(
    w: Float,
    h: Float,
    px: Float,
    actProgress: Float,
    elapsedSec: Float,
    animFrame: Int,
    alpha: Float
) {
    val sp = px * 1.15f
    val holeCx = w * 0.62f
    val holeCy = h * 0.68f
    val waterDark = Color(0xFF042238)
    val waterMid = Color(0xFF0277BD)
    val iceRim = Color(0xFFE1F5FE)

    // Smoothly carve open the frozen glass circular hole at start of Act 3
    val cutEase = (actProgress / 0.22f).coerceIn(0f, 1f)
    val holeRx = (9.5f * cutEase).roundToInt()
    val holeRy = (4.5f * cutEase).roundToInt()
    val ripple = (elapsedSec * 3f).toInt() % 3

    if (holeRx >= 1 && holeRy >= 1) {
        // Cut circular glass lid sliding cleanly off to the right side!
        val slideOffset = ((actProgress - 0.12f) / 0.20f).coerceIn(0f, 1f) * 20 * px
        val lidCx = holeCx + slideOffset
        val lidCy = holeCy - 1.5f * px
        if (slideOffset > 2f) {
            drawOval(
                color = Color(0xFF0A1E33).copy(alpha = 0.30f * alpha),
                topLeft = Offset(lidCx - 8 * px, lidCy - 2 * px),
                size = Size(16 * px, 6.5f * px)
            )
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

        // Open deep Arctic water circle cut right into the frozen glass pane
        for (dy in -holeRy..holeRy) {
            for (dx in -holeRx..holeRx) {
                val nd = (dx * dx) / (holeRx * holeRx + 0.1f) + (dy * dy) / (holeRy * holeRy + 0.1f)
                val sx = floor((holeCx + dx * px) / px) * px
                val sy = floor((holeCy + dy * px) / px) * px
                if (nd <= 0.78f) {
                    val isWave = (abs(dx) + ripple) % 4 == 0 && dy == 0
                    drawRect(
                        color = (if (isWave) waterMid else waterDark).copy(alpha = 0.92f * alpha),
                        topLeft = Offset(sx, sy),
                        size = Size(px + 0.3f, px + 0.3f)
                    )
                } else if (nd <= 1.18f) {
                    drawRect(
                        color = (if (dy < 0) iceRim else Color(0xFFB3E5FC)).copy(alpha = 0.96f * alpha),
                        topLeft = Offset(sx, sy),
                        size = Size(px + 0.3f, px + 0.3f)
                    )
                }
            }
        }
    }

    // Ice-cutting sparkle ring burst while carving the circle
    if (actProgress in 0.02f..0.24f) {
        val sparkA = (1f - abs(actProgress - 0.13f) / 0.11f).coerceIn(0f, 1f) * alpha
        for (k in 0..7) {
            val a = k * (PI.toFloat() / 4f) + elapsedSec * 5f
            val sx = holeCx + cos(a) * (holeRx + 2) * px
            val sy = holeCy + sin(a) * (holeRy + 1.5f) * px
            drawRect(Color.White.copy(alpha = sparkA), Offset(sx, sy), Size(px * 1.1f, px * 1.1f))
        }
    }

    // Tiny pixel ice fisher slides in from left to sit beside the cut frozen glass hole
    val walkIn = ((actProgress - 0.04f) / 0.20f).coerceIn(0f, 1f)
    val walkOut = if (actProgress > 0.88f) ((actProgress - 0.88f) / 0.12f) else 0f
    val targetX = holeCx - 17 * sp
    val fisherX = targetX - (1f - walkIn) * w * 0.38f - walkOut * w * 0.42f
    val fisherY = holeCy - 9 * sp
    val fishCycle = ((actProgress - 0.36f) / 0.46f).coerceIn(0f, 1f)
    val fishJumping = actProgress in 0.48f..0.82f

    if (fisherX > -20 * sp) {
        drawOval(
            color = Color(0xFF0A1E33).copy(alpha = 0.34f * alpha),
            topLeft = Offset(fisherX, holeCy + 1.5f * sp),
            size = Size(11f * sp, 2.8f * sp)
        )
        val fisher = if (fishJumping && animFrame == 1) PixelArtSprites.iceFisherFrameB else PixelArtSprites.iceFisherFrameA
        fisher.draw(this, fisherX, fisherY, sp, alpha = alpha)

        if (walkIn >= 0.96f && walkOut <= 0.04f) {
            // Fishing line dipping from rod tip down straight into the cut frozen glass circle!
            val rodTipX = fisherX + (if (fishJumping && animFrame == 1) 10 else 11) * sp
            val rodTipY = fisherY + (if (fishJumping && animFrame == 1) 3 else 7) * sp
            drawLine(
                color = Color.White.copy(alpha = 0.85f * alpha),
                start = Offset(rodTipX, rodTipY),
                end = Offset(holeCx, holeCy),
                strokeWidth = 1.dp.toPx()
            )
        }
    }

    // Leaping shimmering pixel fish & cyan splash droplets emerging from the frozen glass hole!
    if (fishJumping) {
        val jumpP = ((fishCycle - 0.26f) / 0.74f).coerceIn(0f, 1f)
        val arc = sin(jumpP * PI.toFloat())
        val fishX = holeCx - 3.5f * sp
        val fishY = holeCy - (2 + arc * 12) * sp
        PixelArtSprites.pixelFish.draw(this, fishX, fishY, sp * 0.95f, alpha = alpha)
        val splashCol = Color(0xFF81D4FA).copy(alpha = (1f - jumpP) * 0.95f * alpha)
        drawRect(splashCol, Offset(holeCx - 5 * sp, holeCy - (2 + arc * 6) * sp), Size(px * 1.1f, px * 1.1f))
        drawRect(splashCol, Offset(holeCx + 5 * sp, holeCy - (2 + arc * 5) * sp), Size(px * 1.1f, px * 1.1f))
    }
}

private fun winterHashFloat(seed: Int, salt: Int): Float {
    var v = seed xor (salt * 0x45d9f3b)
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = ((v ushr 16) xor v) * 0x45d9f3b
    v = (v ushr 16) xor v
    return ((v and 0x7FFFFFFF) % 10000) / 10000f
}
