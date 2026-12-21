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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.effects.SeasonVectorArt.drawAnimatedCharacter
import com.example.effects.SeasonVectorArt.drawButterfly
import com.example.effects.SeasonVectorArt.drawDetailedKite
import com.example.effects.SeasonVectorArt.drawFishingSetup
import com.example.effects.SeasonVectorArt.drawFluffyCloud
import com.example.effects.SeasonVectorArt.drawFootball
import com.example.effects.SeasonVectorArt.drawIceCreamCart
import com.example.effects.SeasonVectorArt.drawLeafyTree
import com.example.effects.SeasonVectorArt.drawSeasonGlassRim
import com.example.effects.SeasonVectorArt.drawSoaringBird
import com.example.effects.SeasonVectorArt.drawSunWithRays
import kotlin.math.sin

/**
 * Full-card animated Summer environment overlay featuring a sunny blue sky, moving clouds,
 * green grass & swaying trees, swimming pool, beach & shimmering lake, butterflies, birds,
 * sunlight rays, and all 5 randomized animated Summer activities.
 */
@Composable
internal fun SummerWorldOverlay(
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
        SummerSceneController(
            seed = System.nanoTime(),
            durationScale = durationScale
        ).also {
            if (reduceMotion) {
                it.startActivity(SummerActivity.KITE_FLYING)
                repeat(45) { _ -> it.update(0.1f) }
            }
        }
    }
    LaunchedEffect(durationScale) {
        controller.durationScale = durationScale
    }

    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            fade.animateTo(1f, tween(durationMillis = 650))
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

    LaunchedEffect(dismissing) {
        if (dismissing) {
            if (!reduceMotion) dismissAnim.animateTo(1f, tween(320))
            onDismiss()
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

            // Translucent sunny sky wash keeping card buttons readable underneath
            val skyTopAlpha = if (reduceTransparency) 0.14f else if (isDark) 0.28f else 0.30f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4FC3F7).copy(alpha = skyTopAlpha),
                        Color(0xFF81D4FA).copy(alpha = skyTopAlpha * 0.45f),
                        Color.Transparent,
                        Color(0xFF66BB6A).copy(alpha = if (reduceTransparency) 0.14f else 0.24f)
                    )
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx)
            )

            // Diagonal warm sunbeams
            if (!isLightQuality && !reduceTransparency) {
                val beamPath = Path().apply {
                    moveTo(w * 0.08f, 0f)
                    lineTo(w * 0.28f, 0f)
                    lineTo(w * 0.56f, h * 0.85f)
                    lineTo(w * 0.24f, h * 0.85f)
                    close()
                }
                drawPath(
                    beamPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF59D).copy(alpha = 0.15f + 0.03f * sin(t * 1.1f)),
                            Color.Transparent
                        )
                    )
                )
            }

            // Glowing summer sun
            drawSunWithRays(
                center = Offset(w * 0.12f, h * 0.17f),
                radius = 15.dp.toPx() * unitScale,
                phase = t,
                coreColor = Color(0xFFFFD54F),
                glowColor = Color(0xFFFFEE58)
            )

            // Moving clouds
            val cloudAlpha = if (isDark) 0.45f else 0.82f
            val cloudCount = if (isLightQuality) 2 else controller.clouds.size
            for (i in 0 until cloudCount) {
                val c = controller.clouds[i]
                drawFluffyCloud(
                    center = Offset(c.x * w, c.y * h),
                    width = c.widthFrac * w,
                    color = Color.White.copy(alpha = cloudAlpha),
                    shadowColor = Color(0xFF81D4FA).copy(alpha = cloudAlpha * 0.28f)
                )
            }

            // Soaring birds
            for (bird in controller.birds) {
                drawSoaringBird(
                    center = Offset(bird.x * w, bird.y * h),
                    scale = 0.72f * unitScale * density * 0.5f,
                    wingPhase = bird.phase,
                    color = if (isDark) Color(0xFFE1F5FE).copy(alpha = 0.78f) else Color(0xFF37474F).copy(alpha = 0.62f)
                )
            }

            // Lush grass & horizon ground band
            val grassTop = h * 0.72f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF66BB6A).copy(alpha = if (reduceTransparency) 0.26f else 0.46f),
                        Color(0xFF43A047).copy(alpha = if (reduceTransparency) 0.30f else 0.54f)
                    ),
                    startY = grassTop,
                    endY = h
                ),
                topLeft = Offset(0f, grassTop),
                size = Size(w, h - grassTop)
            )

            // Swimming pool on the left (always subtly present, brighter during POOL_SWIMMING)
            val isSwimming = controller.currentActivity == SummerActivity.POOL_SWIMMING
            val poolAlpha = if (isSwimming) 0.88f else 0.48f
            val poolRectTop = Offset(w * 0.12f, h * 0.67f)
            val poolSize = Size(w * 0.41f, h * 0.20f)
            drawRoundRect(
                color = Color(0xFFECEFF1).copy(alpha = poolAlpha * 0.9f),
                topLeft = Offset(poolRectTop.x - 4f, poolRectTop.y - 3f),
                size = Size(poolSize.width + 8f, poolSize.height + 6f),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF26C6DA).copy(alpha = poolAlpha),
                        Color(0xFF00ACC1).copy(alpha = poolAlpha)
                    ),
                    startY = poolRectTop.y,
                    endY = poolRectTop.y + poolSize.height
                ),
                topLeft = poolRectTop,
                size = poolSize,
                cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())
            )
            // Pool wave shimmer lines
            for (r in 0..2) {
                val ry = poolRectTop.y + poolSize.height * (0.28f + r * 0.26f)
                val sx = sin(t * 2.2f + r) * 5f
                drawLine(
                    color = Color.White.copy(alpha = 0.36f * poolAlpha),
                    start = Offset(poolRectTop.x + 12f + sx, ry),
                    end = Offset(poolRectTop.x + poolSize.width - 14f + sx, ry),
                    strokeWidth = 1.6f
                )
            }

            // Sandy beach + sparkling lake on the right
            val beachAlpha = if (controller.currentActivity == SummerActivity.LAKE_FISHING) 0.85f else 0.50f
            drawOval(
                color = Color(0xFFFFE082).copy(alpha = beachAlpha),
                topLeft = Offset(w * 0.58f, h * 0.72f),
                size = Size(w * 0.46f, h * 0.28f)
            )
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF29B6F6).copy(alpha = beachAlpha),
                        Color(0xFF0288D1).copy(alpha = beachAlpha)
                    )
                ),
                topLeft = Offset(w * 0.65f, h * 0.76f),
                size = Size(w * 0.42f, h * 0.24f)
            )

            // Swaying summer trees along edges
            val treeSway = sin(t * 1.15f) * 2.2f
            val artScale = unitScale * density * 0.44f
            drawLeafyTree(
                base = Offset(w * 0.06f, h * 0.75f),
                scale = artScale * 1.05f,
                swayDeg = treeSway,
                trunkColor = Color(0xFF6D4C41),
                foliageDark = Color(0xFF2E7D32),
                foliageLight = Color(0xFF66BB6A)
            )
            drawLeafyTree(
                base = Offset(w * 0.94f, h * 0.74f),
                scale = artScale * 0.92f,
                swayDeg = -treeSway * 0.8f,
                trunkColor = Color(0xFF6D4C41),
                foliageDark = Color(0xFF388E3C),
                foliageLight = Color(0xFF81C784)
            )

            // Football pitch chalk line during football activity
            if (controller.currentActivity == SummerActivity.FOOTBALL_MATCH) {
                drawLine(
                    color = Color.White.copy(alpha = 0.55f),
                    start = Offset(w * 0.50f, h * 0.74f),
                    end = Offset(w * 0.50f, h * 0.92f),
                    strokeWidth = 2f
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.50f),
                    radius = 12.dp.toPx(),
                    center = Offset(w * 0.50f, h * 0.82f),
                    style = Stroke(width = 1.6f)
                )
            }

            // Active animated characters & props
            val charScale = unitScale * density * 0.46f

            if (controller.cartActive) {
                drawIceCreamCart(
                    pos = Offset(controller.cartX * w, controller.cartY * h),
                    scale = charScale,
                    facingRight = controller.cartFacingRight,
                    wheelPhase = controller.cartWheelPhase
                )
            }

            for (actor in controller.actors) {
                if (!actor.active) continue
                val pos = Offset(actor.x * w, actor.y * h)
                drawAnimatedCharacter(
                    pos = pos,
                    scale = charScale,
                    facingRight = actor.facingRight,
                    locomotion = actor.locomotion,
                    phase = actor.phase,
                    appearance = actor.appearance,
                    accessory = actor.accessory,
                    showShadow = actor.locomotion != SeasonLocomotion.SWIMMING
                )
                if (controller.currentActivity == SummerActivity.KITE_FLYING) {
                    val handOffsetX = (if (actor.facingRight) 6f else -6f) * charScale
                    val handPos = Offset(pos.x + handOffsetX, pos.y - 28f * charScale)
                    drawDetailedKite(
                        anchorHand = handPos,
                        kitePos = Offset(actor.kiteX * w, actor.kiteY * h),
                        scale = charScale,
                        primaryColor = Color(actor.kiteColorPrimary),
                        secondaryColor = Color(actor.kiteColorSecondary),
                        phase = t + actor.slot * 1.3f,
                        isFlying = actor.kiteFlying
                    )
                }
            }

            // Fishing rod, line, jumping fish & storage bucket
            if (controller.currentActivity == SummerActivity.LAKE_FISHING) {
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

            // Football
            if (controller.currentActivity == SummerActivity.FOOTBALL_MATCH) {
                drawFootball(
                    center = Offset(controller.ballX * w, controller.ballY * h),
                    radius = 5.0f * charScale,
                    spinRad = controller.ballSpin
                )
            }

            // Butterflies fluttering above grass
            val butterflyCount = if (isLightQuality) 2 else controller.butterflies.size
            for (i in 0 until butterflyCount) {
                val b = controller.butterflies[i]
                drawButterfly(
                    center = Offset(b.x * w, b.y * h),
                    scale = charScale * 0.85f,
                    wingPhase = b.phase,
                    color = Color(b.colorArgb)
                )
            }

            // Glowing sunny rim
            drawSeasonGlassRim(
                cornerRadiusPx = cornerPx,
                rimColor = Color(0xFFFFCA28),
                secondaryGlow = Color(0xFF4FC3F7),
                isDark = isDark
            )
        }

        // Dismiss button (minimum 48.dp touch target, only interactive part of overlay)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .minimumInteractiveComponentSize()
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (isDark) 0.45f else 0.34f))
                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                .clickable(enabled = !dismissing) { dismissing = true }
                .testTag("summer_world_dismiss_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss Summer animation",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
