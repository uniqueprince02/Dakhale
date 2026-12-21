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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.effects.SeasonVectorArt.drawAnimatedCharacter
import com.example.effects.SeasonVectorArt.drawAutumnLeaf
import com.example.effects.SeasonVectorArt.drawFluffyCloud
import com.example.effects.SeasonVectorArt.drawLeafyTree
import com.example.effects.SeasonVectorArt.drawSeasonGlassRim
import com.example.effects.SeasonVectorArt.drawSunWithRays
import kotlin.math.sin

/**
 * Full-card animated Autumn environment overlay with warm golden sunset sky, falling maple leaves,
 * amber/crimson swaying trees, cozy park path, leaf piles, bench, and 4 animated Autumn activities.
 */
@Composable
internal fun AutumnWorldOverlay(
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
        AutumnSceneController(
            seed = System.nanoTime(),
            durationScale = durationScale
        ).also {
            if (reduceMotion) {
                it.startActivity(AutumnActivity.SCARF_STROLL)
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

            // Warm golden-hour gradient wash
            val topAlpha = if (reduceTransparency) 0.14f else if (isDark) 0.28f else 0.26f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFB74D).copy(alpha = topAlpha),
                        Color(0xFFFF8A65).copy(alpha = topAlpha * 0.45f),
                        Color.Transparent,
                        Color(0xFFBF360C).copy(alpha = topAlpha * 0.55f)
                    )
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx)
            )

            // Soft golden sun
            drawSunWithRays(
                center = Offset(w * 0.84f, h * 0.19f),
                radius = 13.dp.toPx() * unitScale,
                phase = t * 0.7f,
                coreColor = Color(0xFFFFCC80),
                glowColor = Color(0xFFFFA726)
            )

            // Warm drifting clouds
            for (c in controller.clouds) {
                drawFluffyCloud(
                    center = Offset(c.x * w, c.y * h),
                    width = c.widthFrac * w,
                    color = Color(0xFFFFF3E0).copy(alpha = if (isDark) 0.36f else 0.68f),
                    shadowColor = Color(0xFFFFAB91).copy(alpha = 0.28f)
                )
            }

            // Warm amber park ground
            val groundTop = h * 0.74f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF8D6E63).copy(alpha = if (reduceTransparency) 0.24f else 0.42f),
                        Color(0xFF5D4037).copy(alpha = if (reduceTransparency) 0.32f else 0.52f)
                    ),
                    startY = groundTop,
                    endY = h
                ),
                topLeft = Offset(0f, groundTop),
                size = Size(w, h - groundTop)
            )

            // Golden/crimson swaying autumn trees
            val sway = sin(t * 1.25f) * 2.8f + controller.windShift * 2.5f
            val artScale = unitScale * density * 0.44f
            drawLeafyTree(
                base = Offset(w * 0.07f, h * 0.76f),
                scale = artScale * 1.05f,
                swayDeg = sway,
                trunkColor = Color(0xFF4E342E),
                foliageDark = Color(0xFFBF360C),
                foliageLight = Color(0xFFEF6C00)
            )
            drawLeafyTree(
                base = Offset(w * 0.93f, h * 0.76f),
                scale = artScale * 0.95f,
                swayDeg = -sway * 0.85f,
                trunkColor = Color(0xFF4E342E),
                foliageDark = Color(0xFFE65100),
                foliageLight = Color(0xFFF9A825)
            )

            // Park bench for tea activity
            if (controller.currentActivity == AutumnActivity.PARK_BENCH_TEA) {
                val bx = w * 0.50f
                val by = h * 0.78f
                drawRoundRect(
                    color = Color(0xFF6D4C41),
                    topLeft = Offset(bx - 34.dp.toPx(), by - 14.dp.toPx()),
                    size = Size(68.dp.toPx(), 6.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF5D4037),
                    topLeft = Offset(bx - 34.dp.toPx(), by - 5.dp.toPx()),
                    size = Size(68.dp.toPx(), 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
            }

            // Golden leaf pile mound for jumping & raking
            if (controller.currentActivity == AutumnActivity.LEAF_PILE_JUMP ||
                controller.currentActivity == AutumnActivity.LEAF_RAKING
            ) {
                val pileW = 54.dp.toPx() * controller.leafPileSize
                val pileH = 18.dp.toPx() * controller.leafPileSize
                drawOval(
                    color = Color(0xFFD84315).copy(alpha = 0.86f),
                    topLeft = Offset(w * 0.50f - pileW * 0.5f, h * 0.82f - pileH * 0.8f),
                    size = Size(pileW, pileH)
                )
                drawOval(
                    color = Color(0xFFF9A825).copy(alpha = 0.82f),
                    topLeft = Offset(w * 0.50f - pileW * 0.36f, h * 0.82f - pileH * 0.92f),
                    size = Size(pileW * 0.72f, pileH * 0.72f)
                )
            }

            // Active characters
            val charScale = unitScale * density * 0.46f
            for (actor in controller.actors) {
                if (!actor.active) continue
                drawAnimatedCharacter(
                    pos = Offset(actor.x * w, (actor.y - actor.jumpOffset) * h),
                    scale = charScale,
                    facingRight = actor.facingRight,
                    locomotion = actor.locomotion,
                    phase = actor.phase,
                    appearance = actor.appearance,
                    accessory = actor.accessory,
                    windShift = controller.windShift
                )
            }

            // Tumbling autumn maple leaves
            val maxLeaves = if (isLightQuality) 18 else controller.leaves.size
            for (i in 0 until maxLeaves) {
                val leaf = controller.leaves[i]
                drawAutumnLeaf(
                    center = Offset(leaf.x * w, leaf.y * h),
                    size = 4.6f * leaf.sizePxScale * unitScale * density * 0.45f,
                    rotationDeg = leaf.rotationDeg,
                    color = Color(leaf.colorArgb).copy(alpha = 0.88f)
                )
            }

            // Warm amber rim glow
            drawSeasonGlassRim(
                cornerRadiusPx = cornerPx,
                rimColor = Color(0xFFEF6C00),
                secondaryGlow = Color(0xFFF9A825),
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
                .background(Color.Black.copy(alpha = if (isDark) 0.45f else 0.34f))
                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                .clickable(enabled = !dismissing) { dismissing = true }
                .testTag("autumn_world_dismiss_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss Autumn animation",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
