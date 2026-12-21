package com.example.effects

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.effects.SeasonVectorArt.drawAnimatedCharacter
import com.example.effects.SeasonVectorArt.drawFishingSetup
import com.example.effects.SeasonVectorArt.drawFluffyCloud
import com.example.effects.SeasonVectorArt.drawFrog
import com.example.effects.SeasonVectorArt.drawLeafyTree
import com.example.effects.SeasonVectorArt.drawLightningBolt
import com.example.effects.SeasonVectorArt.drawPaperBoat
import com.example.effects.SeasonVectorArt.drawSeasonGlassRim
import kotlin.math.sin

/**
 * Full-card animated Monsoon environment overlay featuring dark clouds, wind-driven rainfall,
 * occasional lightning & thunder pulse, wet roads & puddles, splashes, flowing water, swaying
 * trees, and all 6 monsoon activities (umbrellas, puddle jumping, paper boat races, raincoat
 * fishing, bicycle riding through puddles, and frogs near water).
 */
@Composable
internal fun MonsoonWorldOverlay(
    isDark: Boolean,
    isVisible: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    powerProfile: EffectPowerProfile,
    durationScale: Float = 1.0f,
    onBlurProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLightQuality = powerProfile.effectiveLightMode
    val fade = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val dismissAnim = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }
    val controller = remember {
        MonsoonSceneController(
            seed = System.nanoTime(),
            durationScale = durationScale
        ).also {
            if (reduceMotion) {
                it.startActivity(MonsoonActivity.UMBRELLA_WALK)
                repeat(45) { _ -> it.update(0.1f) }
            }
        }
    }
    LaunchedEffect(durationScale) {
        controller.durationScale = durationScale
    }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) fade.animateTo(1f, tween(650))
    }
    LaunchedEffect(dismissing) {
        if (dismissing) {
            if (!reduceMotion) dismissAnim.animateTo(1f, tween(320))
            onDismiss()
        }
    }
    LaunchedEffect(isVisible, reduceMotion) {
        if (!isVisible || reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    controller.update(dt)
                    frameTick++
                }
                lastNanos = now
            }
        }
    }

    val overlayAlpha = fade.value * (1f - dismissAnim.value)
    LaunchedEffect(overlayAlpha) {
        onBlurProgressChanged(overlayAlpha)
    }
    val cardRadius = 28.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .clip(RoundedCornerShape(cardRadius))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { }
        ) {
            val _tick = frameTick
            val w = size.width
            val h = size.height
            val unitScale = (w / 340.dp.toPx()).coerceIn(0.75f, 1.35f)
            val cornerPx = cardRadius.toPx()
            val t = controller.worldTimeSec

            // Moody monsoon cloud-wash gradient (translucent for crisp button readability)
            val tintAlpha = if (reduceTransparency) 0.16f else if (isDark) 0.36f else 0.28f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF263238).copy(alpha = tintAlpha),
                        Color(0xFF37474F).copy(alpha = tintAlpha * 0.55f),
                        Color(0xFF1E3A5F).copy(alpha = tintAlpha * 0.28f),
                        Color(0xFF1565C0).copy(alpha = tintAlpha * 0.45f)
                    )
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx)
            )

            // Occasional lightning ambient flash & bolt
            if (!isLightQuality && controller.lightningAlpha > 0.03f) {
                drawRoundRect(
                    color = Color(0xFFE1F5FE).copy(alpha = controller.lightningAlpha * 0.18f),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
                drawLightningBolt(
                    startX = controller.lightningX * w,
                    height = h * 0.72f,
                    alpha = controller.lightningAlpha * 0.85f
                )
            }

            // Dark drifting monsoon clouds
            val cloudAlpha = if (isDark) 0.62f else 0.52f
            for (i in 0..3) {
                val cx = ((controller.cloudOffset + i * 0.28f) % 1.24f - 0.12f) * w
                drawFluffyCloud(
                    center = Offset(cx, h * (0.11f + (i % 2) * 0.05f)),
                    width = w * (0.24f + (i % 2) * 0.06f),
                    color = Color(0xFF455A64).copy(alpha = cloudAlpha),
                    shadowColor = Color(0xFF263238).copy(alpha = cloudAlpha * 0.7f)
                )
            }

            // Wet road & flowing water strip at bottom
            val groundTop = h * 0.74f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF37474F).copy(alpha = if (reduceTransparency) 0.30f else 0.52f),
                        Color(0xFF263238).copy(alpha = if (reduceTransparency) 0.36f else 0.60f)
                    ),
                    startY = groundTop,
                    endY = h
                ),
                topLeft = Offset(0f, groundTop),
                size = Size(w, h - groundTop)
            )
            // Flowing monsoon stream ribbon
            val streamY = h * 0.82f
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF0288D1).copy(alpha = 0.56f),
                        Color(0xFF26C6DA).copy(alpha = 0.62f),
                        Color(0xFF0277BD).copy(alpha = 0.56f)
                    )
                ),
                topLeft = Offset(0f, streamY),
                size = Size(w, h - streamY)
            )
            // Animated flowing current lines
            val flowShift = (t * 46f) % 48f
            for (fx in -1..9) {
                val xStart = fx * 48f + flowShift
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(xStart, streamY + 10f + (fx % 2) * 10f),
                    end = Offset(xStart + 20f, streamY + 10f + (fx % 2) * 10f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }

            // Glistening puddles
            val puddleXs = floatArrayOf(0.28f, 0.52f, 0.74f)
            for (px in puddleXs) {
                drawOval(
                    color = Color(0xFF81D4FA).copy(alpha = 0.36f),
                    topLeft = Offset(px * w - 26.dp.toPx(), h * 0.785f),
                    size = Size(52.dp.toPx(), 11.dp.toPx())
                )
            }

            // Expanding puddle & stream ripples
            for (r in controller.ripples) {
                if (!r.active) continue
                val rw = r.radius * w * 1.4f
                val rh = r.radius * h * 0.55f
                drawOval(
                    color = Color(0xFFE1F5FE).copy(alpha = r.alpha),
                    topLeft = Offset(r.x * w - rw * 0.5f, r.y * h - rh * 0.5f),
                    size = Size(rw, rh),
                    style = Stroke(width = 1.3f)
                )
            }

            // Swaying wind-blown trees
            val treeSway = controller.windStrength * 9f + sin(t * 2.4f) * 3.5f
            val artScale = unitScale * density * 0.44f
            drawLeafyTree(
                base = Offset(w * 0.06f, h * 0.76f),
                scale = artScale * 1.0f,
                swayDeg = treeSway,
                trunkColor = Color(0xFF4E342E),
                foliageDark = Color(0xFF1B5E20),
                foliageLight = Color(0xFF388E3C)
            )
            drawLeafyTree(
                base = Offset(w * 0.94f, h * 0.75f),
                scale = artScale * 0.90f,
                swayDeg = treeSway * 0.85f,
                trunkColor = Color(0xFF4E342E),
                foliageDark = Color(0xFF1B5E20),
                foliageLight = Color(0xFF2E7D32)
            )

            // Active characters, boats, frogs, fishing setup
            val charScale = unitScale * density * 0.46f

            for (actor in controller.actors) {
                if (!actor.active) continue
                val drawPos = Offset(actor.x * w, (actor.y - actor.jumpOffset) * h)
                drawAnimatedCharacter(
                    pos = drawPos,
                    scale = charScale,
                    facingRight = actor.facingRight,
                    locomotion = actor.locomotion,
                    phase = actor.phase,
                    appearance = actor.appearance,
                    accessory = actor.accessory,
                    windShift = controller.windStrength
                )
            }

            if (controller.currentActivity == MonsoonActivity.PAPER_BOAT_RACE) {
                for (boat in controller.boats) {
                    if (!boat.active) continue
                    val bobY = sin(boat.phase) * 2.5f
                    drawPaperBoat(
                        center = Offset(boat.x * w, boat.y * h + bobY),
                        scale = charScale * 0.95f,
                        color = Color(boat.colorArgb),
                        tiltDeg = sin(boat.phase * 0.9f) * 8f
                    )
                }
            }

            if (controller.currentActivity == MonsoonActivity.RAINCOAT_FISHING) {
                val fisher = controller.actors[0]
                if (fisher.locomotion == SeasonLocomotion.SITTING) {
                    drawFishingSetup(
                        handPos = Offset(fisher.x * w + 6f * charScale, fisher.y * h - 18f * charScale),
                        bobberPos = Offset(controller.fishBobberX * w, controller.fishBobberY * h),
                        facingRight = true,
                        scale = charScale,
                        caughtFishProgress = controller.fishCatchProgress,
                        bucketPos = Offset(fisher.x * w - 16f * charScale, fisher.y * h),
                        fishCount = controller.fishCaughtCount
                    )
                }
            }

            if (controller.currentActivity == MonsoonActivity.FROGS_BY_WATER) {
                for (frog in controller.frogs) {
                    if (!frog.active) continue
                    drawFrog(
                        pos = Offset(frog.x * w, frog.y * h),
                        scale = charScale * 0.92f,
                        facingRight = frog.facingRight,
                        hopLift = frog.hopOffset * h,
                        croakPulse = frog.croakPulse
                    )
                }
            }

            // Dynamic splash droplets
            for (s in controller.splashes) {
                if (!s.active) continue
                val a = (1f - s.life / s.maxLife).coerceIn(0f, 1f)
                drawCircle(
                    color = Color(0xFFE1F5FE).copy(alpha = a * 0.85f),
                    radius = 2.0f * unitScale,
                    center = Offset(s.x * w, s.y * h)
                )
            }

            // Slanted animated rainfall streaks
            val maxDrops = if (isLightQuality) 28 else controller.raindrops.size
            for (i in 0 until maxDrops) {
                val d = controller.raindrops[i]
                val sx = d.x * w
                val sy = d.y * h
                val len = d.length * h
                val dx = len * controller.windStrength * 0.42f
                drawLine(
                    color = Color(0xFFB3E5FC).copy(alpha = 0.25f + d.depth * 0.38f),
                    start = Offset(sx, sy),
                    end = Offset(sx + dx, sy + len),
                    strokeWidth = 0.9f + d.depth * 0.9f,
                    cap = StrokeCap.Round
                )
            }

            // Rain-tinted glowing rim
            drawSeasonGlassRim(
                cornerRadiusPx = cornerPx,
                rimColor = Color(0xFF4FC3F7),
                secondaryGlow = Color(0xFF78909C),
                isDark = isDark
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .minimumInteractiveComponentSize()
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (isDark) 0.48f else 0.36f))
                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                .clickable(enabled = !dismissing) { dismissing = true }
                .testTag("monsoon_world_dismiss_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss Monsoon animation",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
