package com.example.effects

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shared four-season identifier mapping cleanly to existing SeasonalThemeCatalog IDs.
 * Winter remains completely untouched in its dedicated files.
 */
enum class SeasonId(val themeId: String, val displayName: String) {
    WINTER("season_winter", "Winter"),
    SUMMER("season_summer", "Summer"),
    MONSOON("season_monsoon", "Monsoon"),
    AUTUMN("season_autumn", "Autumn");

    companion object {
        fun fromThemeId(id: String?): SeasonId? = entries.firstOrNull { it.themeId == id }
    }
}

enum class SeasonLocomotion {
    IDLE,
    WALKING,
    RUNNING,
    SITTING,
    JUMPING,
    SWIMMING,
    CYCLING,
    SQUATTING
}

enum class SeasonAccessory {
    NONE,
    SUN_HAT,
    CAP,
    UMBRELLA,
    RAINCOAT,
    SCARF,
    RAKE,
    KITE_SPOOL,
    TEA_MUG,
    ICE_CREAM_CONE
}

data class SeasonCharacterAppearance(
    val heightScale: Float,
    val widthScale: Float,
    val skinColor: Long,
    val hairColor: Long,
    val shirtColor: Long,
    val bottomColor: Long,
    val accentColor: Long,
    val shoeColor: Long,
    val hatStyle: Int,
    val hairStyle: Int,
    val outfitSignature: Int
)

/**
 * Generates randomized, visually distinct character appearances without repeating
 * consecutive signatures for the same slot or duplicating outfits inside a group.
 */
class SeasonAppearanceRandomizer(seed: Long) {
    private val rng = Random(seed)
    private val lastSlotSignatures = IntArray(12) { -1 }

    private val skinPalette = longArrayOf(
        0xFFF6D2B8L, 0xFFE8BA95L, 0xFFD49A71L, 0xFFB87852L, 0xFF91593AL, 0xFFFADEC9L
    )
    private val hairPalette = longArrayOf(
        0xFF231F20L, 0xFF3E2723L, 0xFF5D4037L, 0xFF8D5524L, 0xFF4E342EL, 0xFF1A1A2EL
    )
    private val summerShirtPalette = longArrayOf(
        0xFFEF5350L, 0xFF42A5F5L, 0xFF66BB6AL, 0xFFFFCA28L, 0xFFAB47BCL, 0xFF26C6DAL, 0xFFFF7043L
    )
    private val monsoonShirtPalette = longArrayOf(
        0xFFFDD835L, 0xFF29B6F6L, 0xFFEC407AL, 0xFF66BB6AL, 0xFFFF7043L, 0xFF7E57C2L, 0xFF26A69AL
    )
    private val autumnShirtPalette = longArrayOf(
        0xFFD84315L, 0xFFEF6C00L, 0xFFC62828L, 0xFF6D4C41L, 0xFF2E7D32L, 0xFFF9A825L, 0xFF5D4037L
    )
    private val bottomPalette = longArrayOf(
        0xFF37474FL, 0xFF1E3A5FL, 0xFF4E342EL, 0xFF455A64L, 0xFF3E2723L, 0xFF263238L
    )
    private val accentPalette = longArrayOf(
        0xFFE53935L, 0xFFFB8C00L, 0xFFFDD835L, 0xFF43A047L, 0xFF00ACC1L, 0xFF5E35B1L, 0xFFD81B60L
    )
    private val shoePalette = longArrayOf(
        0xFF263238L, 0xFF4E342EL, 0xFFD32F2FL, 0xFF1565C0L, 0xFFF5F5F5L
    )

    fun nextFloat(): Float = rng.nextFloat()
    fun nextFloat(min: Float, max: Float): Float = min + rng.nextFloat() * (max - min)
    fun nextInt(bound: Int): Int = rng.nextInt(bound)

    fun nextAppearance(
        season: SeasonId,
        slotIndex: Int,
        usedSignaturesInGroup: MutableSet<Int>? = null
    ): SeasonCharacterAppearance {
        val shirts = when (season) {
            SeasonId.SUMMER -> summerShirtPalette
            SeasonId.MONSOON -> monsoonShirtPalette
            SeasonId.AUTUMN -> autumnShirtPalette
            SeasonId.WINTER -> summerShirtPalette
        }
        val prevSig = if (slotIndex in lastSlotSignatures.indices) lastSlotSignatures[slotIndex] else -1
        var chosen: SeasonCharacterAppearance? = null
        repeat(16) {
            val sIdx = rng.nextInt(shirts.size)
            val aIdx = rng.nextInt(accentPalette.size)
            val bIdx = rng.nextInt(bottomPalette.size)
            val sig = sIdx * 100 + aIdx * 10 + bIdx
            if (sig != prevSig && (usedSignaturesInGroup == null || sig !in usedSignaturesInGroup)) {
                chosen = SeasonCharacterAppearance(
                    heightScale = 0.88f + rng.nextFloat() * 0.24f,
                    widthScale = 0.92f + rng.nextFloat() * 0.16f,
                    skinColor = skinPalette[rng.nextInt(skinPalette.size)],
                    hairColor = hairPalette[rng.nextInt(hairPalette.size)],
                    shirtColor = shirts[sIdx],
                    bottomColor = bottomPalette[bIdx],
                    accentColor = accentPalette[aIdx],
                    shoeColor = shoePalette[rng.nextInt(shoePalette.size)],
                    hatStyle = rng.nextInt(3),
                    hairStyle = rng.nextInt(3),
                    outfitSignature = sig
                )
                return@repeat
            }
        }
        val result = chosen ?: SeasonCharacterAppearance(
            heightScale = 1f,
            widthScale = 1f,
            skinColor = skinPalette[slotIndex % skinPalette.size],
            hairColor = hairPalette[slotIndex % hairPalette.size],
            shirtColor = shirts[slotIndex % shirts.size],
            bottomColor = bottomPalette[slotIndex % bottomPalette.size],
            accentColor = accentPalette[(slotIndex + 2) % accentPalette.size],
            shoeColor = shoePalette[slotIndex % shoePalette.size],
            hatStyle = slotIndex % 3,
            hairStyle = slotIndex % 3,
            outfitSignature = (slotIndex * 37 + rng.nextInt(999))
        )
        if (slotIndex in lastSlotSignatures.indices) {
            lastSlotSignatures[slotIndex] = result.outfitSignature
        }
        usedSignaturesInGroup?.add(result.outfitSignature)
        return result
    }
}

/**
 * Shuffled-bag activity scheduler guaranteeing every activity runs in randomized order
 * without immediate back-to-back repeats across cycles.
 */
class ShuffledActivityBag<T>(
    private val items: List<T>,
    private val rng: Random
) {
    private val queue = ArrayDeque<T>()
    private var lastPicked: T? = null

    fun next(): T {
        if (queue.isEmpty()) {
            val shuffled = items.toMutableList()
            for (i in shuffled.lastIndex downTo 1) {
                val j = rng.nextInt(i + 1)
                val tmp = shuffled[i]
                shuffled[i] = shuffled[j]
                shuffled[j] = tmp
            }
            if (shuffled.size > 1 && shuffled.first() == lastPicked) {
                val tmp = shuffled[0]
                shuffled[0] = shuffled[shuffled.lastIndex]
                shuffled[shuffled.lastIndex] = tmp
            }
            queue.addAll(shuffled)
        }
        val picked = queue.removeFirst()
        lastPicked = picked
        return picked
    }
}

/**
 * Shared procedural vector Canvas drawing helpers for Summer, Monsoon, and Autumn worlds.
 * No skating drawing lives here — skating is strictly Winter-only.
 */
object SeasonVectorArt {

    fun DrawScope.drawSeasonGlassRim(
        cornerRadiusPx: Float,
        rimColor: Color,
        secondaryGlow: Color,
        isDark: Boolean
    ) {
        val cr = CornerRadius(cornerRadiusPx, cornerRadiusPx)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.50f else 0.72f),
                    rimColor.copy(alpha = if (isDark) 0.58f else 0.42f),
                    secondaryGlow.copy(alpha = if (isDark) 0.44f else 0.34f)
                )
            ),
            cornerRadius = cr,
            style = Stroke(width = 2.0f)
        )
        drawRoundRect(
            color = rimColor.copy(alpha = if (isDark) 0.16f else 0.10f),
            cornerRadius = cr,
            style = Stroke(width = 6.0f)
        )
    }

    fun DrawScope.drawSunWithRays(
        center: Offset,
        radius: Float,
        phase: Float,
        coreColor: Color,
        glowColor: Color
    ) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.45f),
                    glowColor.copy(alpha = 0.15f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 3.1f
            ),
            radius = radius * 3.1f,
            center = center
        )
        val rayCount = 10
        for (i in 0 until rayCount) {
            val angle = phase * 0.25f + i * (2f * PI.toFloat() / rayCount)
            val pulse = 1.0f + 0.16f * sin(phase * 1.8f + i * 0.9f)
            val inner = radius * 1.25f
            val outer = radius * 1.85f * pulse
            drawLine(
                color = glowColor.copy(alpha = 0.42f),
                start = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
                end = Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
                strokeWidth = radius * 0.14f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color = coreColor, radius = radius, center = center)
        drawCircle(
            color = Color.White.copy(alpha = 0.55f),
            radius = radius * 0.55f,
            center = Offset(center.x - radius * 0.2f, center.y - radius * 0.2f)
        )
    }

    fun DrawScope.drawFluffyCloud(
        center: Offset,
        width: Float,
        color: Color,
        shadowColor: Color
    ) {
        val h = width * 0.32f
        drawOval(
            color = shadowColor,
            topLeft = Offset(center.x - width * 0.48f, center.y - h * 0.15f),
            size = Size(width * 0.96f, h * 0.72f)
        )
        drawCircle(color = color, radius = h * 0.62f, center = Offset(center.x - width * 0.24f, center.y + h * 0.05f))
        drawCircle(color = color, radius = h * 0.80f, center = Offset(center.x, center.y - h * 0.16f))
        drawCircle(color = color, radius = h * 0.58f, center = Offset(center.x + width * 0.24f, center.y + h * 0.08f))
    }

    fun DrawScope.drawLeafyTree(
        base: Offset,
        scale: Float,
        swayDeg: Float,
        trunkColor: Color,
        foliageDark: Color,
        foliageLight: Color
    ) {
        val trunkH = 26f * scale
        val trunkW = 5.5f * scale
        rotate(degrees = swayDeg, pivot = base) {
            drawRoundRect(
                color = trunkColor,
                topLeft = Offset(base.x - trunkW * 0.5f, base.y - trunkH),
                size = Size(trunkW, trunkH + 2f * scale),
                cornerRadius = CornerRadius(trunkW * 0.3f)
            )
            val crownCenter = Offset(base.x, base.y - trunkH - 6f * scale)
            drawCircle(
                color = foliageDark,
                radius = 15f * scale,
                center = Offset(crownCenter.x - 9f * scale, crownCenter.y + 4f * scale)
            )
            drawCircle(
                color = foliageDark,
                radius = 15f * scale,
                center = Offset(crownCenter.x + 9f * scale, crownCenter.y + 4f * scale)
            )
            drawCircle(
                color = foliageLight,
                radius = 17f * scale,
                center = Offset(crownCenter.x, crownCenter.y - 4f * scale)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = 8f * scale,
                center = Offset(crownCenter.x - 4f * scale, crownCenter.y - 9f * scale)
            )
        }
    }

    fun DrawScope.drawAnimatedCharacter(
        pos: Offset,
        scale: Float,
        facingRight: Boolean,
        locomotion: SeasonLocomotion,
        phase: Float,
        appearance: SeasonCharacterAppearance,
        accessory: SeasonAccessory = SeasonAccessory.NONE,
        windShift: Float = 0f,
        showShadow: Boolean = true
    ) {
        val dir = if (facingRight) 1f else -1f
        val hScale = scale * appearance.heightScale
        val wScale = scale * appearance.widthScale
        val skin = Color(appearance.skinColor)
        val hair = Color(appearance.hairColor)
        val shirt = Color(appearance.shirtColor)
        val bottom = Color(appearance.bottomColor)
        val accent = Color(appearance.accentColor)
        val shoe = Color(appearance.shoeColor)

        if (locomotion == SeasonLocomotion.SWIMMING) {
            // Horizontal freestyle swimmer with alternating strokes & flutter kick
            val bodyLen = 22f * wScale
            val kick = sin(phase * 4.5f) * 3.5f * hScale
            val armReach = sin(phase * 2.2f)
            val strokeLift = cos(phase * 2.2f)
            // Foam wake behind feet
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = 4f * scale + abs(sin(phase * 3f)) * 2.5f * scale,
                center = Offset(pos.x - dir * bodyLen * 0.65f, pos.y + 1f * scale)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.30f),
                radius = 2.6f * scale,
                center = Offset(pos.x - dir * bodyLen * 0.92f, pos.y - 1f * scale)
            )
            // Kicking legs
            drawLine(
                color = skin,
                start = Offset(pos.x - dir * bodyLen * 0.2f, pos.y),
                end = Offset(pos.x - dir * bodyLen * 0.62f, pos.y + kick),
                strokeWidth = 3.2f * wScale,
                cap = StrokeCap.Round
            )
            drawLine(
                color = skin,
                start = Offset(pos.x - dir * bodyLen * 0.2f, pos.y + 1f * scale),
                end = Offset(pos.x - dir * bodyLen * 0.62f, pos.y - kick),
                strokeWidth = 3.2f * wScale,
                cap = StrokeCap.Round
            )
            // Swimsuit torso
            drawLine(
                color = shirt,
                start = Offset(pos.x - dir * bodyLen * 0.22f, pos.y),
                end = Offset(pos.x + dir * bodyLen * 0.22f, pos.y - 1f * scale),
                strokeWidth = 6.2f * wScale,
                cap = StrokeCap.Round
            )
            // Alternating freestyle arm arc
            drawLine(
                color = skin,
                start = Offset(pos.x + dir * bodyLen * 0.16f, pos.y - 1f * scale),
                end = Offset(pos.x + dir * (bodyLen * 0.16f + armReach * 10f * wScale), pos.y - 2f * scale - maxOf(0f, strokeLift) * 7f * hScale),
                strokeWidth = 2.8f * wScale,
                cap = StrokeCap.Round
            )
            // Head + swim cap
            val headCenter = Offset(pos.x + dir * bodyLen * 0.38f, pos.y - 3.2f * hScale)
            drawCircle(color = skin, radius = 4.6f * hScale, center = headCenter)
            drawArc(
                color = accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(headCenter.x - 4.7f * hScale, headCenter.y - 4.8f * hScale),
                size = Size(9.4f * hScale, 9.2f * hScale)
            )
            return
        }

        if (locomotion == SeasonLocomotion.CYCLING) {
            drawCyclist(
                pos = pos,
                scale = scale,
                facingRight = facingRight,
                pedalPhase = phase,
                appearance = appearance,
                bikeColor = accent
            )
            return
        }

        // Shadow on ground
        if (showShadow) {
            val shadowScale = if (locomotion == SeasonLocomotion.JUMPING) 0.72f else 1f
            drawOval(
                color = Color.Black.copy(alpha = 0.22f),
                topLeft = Offset(pos.x - 8f * wScale * shadowScale, pos.y - 2f * scale),
                size = Size(16f * wScale * shadowScale, 4.2f * scale * shadowScale)
            )
        }

        val bob = when (locomotion) {
            SeasonLocomotion.WALKING -> abs(sin(phase)) * 1.8f * hScale
            SeasonLocomotion.RUNNING -> abs(sin(phase)) * 3.0f * hScale
            SeasonLocomotion.IDLE -> sin(phase * 0.8f) * 0.6f * hScale
            SeasonLocomotion.JUMPING -> 0f
            SeasonLocomotion.SITTING, SeasonLocomotion.SQUATTING -> 0f
            else -> 0f
        }
        val leanDeg = when (locomotion) {
            SeasonLocomotion.RUNNING -> dir * 13f
            SeasonLocomotion.WALKING -> dir * 3.5f
            SeasonLocomotion.SQUATTING -> dir * 12f
            else -> 0f
        }

        val hipY = when (locomotion) {
            SeasonLocomotion.SITTING -> pos.y - 7f * hScale
            SeasonLocomotion.SQUATTING -> pos.y - 8.5f * hScale
            else -> pos.y - 12.5f * hScale - bob
        }
        val shoulderY = hipY - 11.5f * hScale
        val headY = shoulderY - 6.2f * hScale

        val legSwing = when (locomotion) {
            SeasonLocomotion.WALKING -> sin(phase) * 5.8f * wScale
            SeasonLocomotion.RUNNING -> sin(phase) * 8.6f * wScale
            SeasonLocomotion.JUMPING -> 4.2f * wScale
            else -> 0f
        }
        val armSwing = when (locomotion) {
            SeasonLocomotion.WALKING -> -sin(phase) * 5.2f * wScale
            SeasonLocomotion.RUNNING -> -sin(phase) * 8.0f * wScale
            SeasonLocomotion.JUMPING -> -5f * wScale
            else -> sin(phase * 0.7f) * 1.2f * wScale
        }

        rotate(degrees = leanDeg, pivot = Offset(pos.x, hipY)) {
            val leftHip = Offset(pos.x - 1.5f * wScale, hipY)
            val rightHip = Offset(pos.x + 1.5f * wScale, hipY)

            // Back leg
            when (locomotion) {
                SeasonLocomotion.SITTING -> {
                    val knee = Offset(rightHip.x + dir * 6f * wScale, hipY + 1f * hScale)
                    val foot = Offset(knee.x + dir * 1.5f * wScale, knee.y + 6.5f * hScale)
                    drawLine(bottom, rightHip, knee, 3.3f * wScale, StrokeCap.Round)
                    drawLine(bottom, knee, foot, 3.0f * wScale, StrokeCap.Round)
                    drawCircle(shoe, 2.0f * wScale, foot)
                }
                SeasonLocomotion.SQUATTING -> {
                    val knee = Offset(rightHip.x + dir * 5.5f * wScale, hipY + 3f * hScale)
                    val foot = Offset(pos.x + dir * 2.5f * wScale, pos.y - 1f * scale)
                    drawLine(bottom, rightHip, knee, 3.2f * wScale, StrokeCap.Round)
                    drawLine(bottom, knee, foot, 3.0f * wScale, StrokeCap.Round)
                    drawCircle(shoe, 2.0f * wScale, foot)
                }
                SeasonLocomotion.JUMPING -> {
                    val lFoot = Offset(pos.x - 4.5f * wScale, pos.y - 4.5f * hScale)
                    val rFoot = Offset(pos.x + 4.5f * wScale, pos.y - 3.5f * hScale)
                    drawLine(bottom, leftHip, lFoot, 3.2f * wScale, StrokeCap.Round)
                    drawLine(bottom, rightHip, rFoot, 3.2f * wScale, StrokeCap.Round)
                    drawCircle(shoe, 2.0f * wScale, lFoot)
                    drawCircle(shoe, 2.0f * wScale, rFoot)
                }
                else -> {
                    val backLift = maxOf(0f, -cos(phase)) * (if (locomotion == SeasonLocomotion.RUNNING) 4.2f else 1.8f) * hScale
                    val frontLift = maxOf(0f, cos(phase)) * (if (locomotion == SeasonLocomotion.RUNNING) 4.2f else 1.8f) * hScale
                    val backFoot = Offset(pos.x - legSwing, pos.y - 1.4f * scale - backLift)
                    val frontFoot = Offset(pos.x + legSwing, pos.y - 1.4f * scale - frontLift)
                    drawLine(bottom, leftHip, backFoot, 3.3f * wScale, StrokeCap.Round)
                    drawCircle(shoe, 2.0f * wScale, backFoot)
                    drawLine(bottom, rightHip, frontFoot, 3.3f * wScale, StrokeCap.Round)
                    drawCircle(shoe, 2.0f * wScale, frontFoot)
                }
            }

            // Back arm
            val shoulder = Offset(pos.x, shoulderY)
            val backHand = if (locomotion == SeasonLocomotion.JUMPING) {
                Offset(shoulder.x - 7f * wScale, shoulderY - 8f * hScale)
            } else {
                Offset(shoulder.x - armSwing, shoulderY + 9.5f * hScale)
            }
            drawLine(shirt, shoulder, backHand, 2.8f * wScale, StrokeCap.Round)
            drawCircle(skin, 1.6f * wScale, backHand)

            // Scarf tail behind torso
            if (accessory == SeasonAccessory.SCARF) {
                val tailWave = sin(phase * 2.2f) * 3.5f * scale
                val scarfPath = Path().apply {
                    moveTo(shoulder.x - dir * 1.5f * wScale, shoulderY + 1f * hScale)
                    quadraticTo(
                        shoulder.x - dir * (7f + abs(windShift) * 5f) * wScale,
                        shoulderY + 2f * hScale + tailWave * 0.5f,
                        shoulder.x - dir * (13f + abs(windShift) * 7f) * wScale,
                        shoulderY + 4.5f * hScale + tailWave
                    )
                }
                drawPath(scarfPath, color = accent, style = Stroke(width = 3.2f * wScale, cap = StrokeCap.Round))
            }

            // Torso (or raincoat poncho)
            if (accessory == SeasonAccessory.RAINCOAT) {
                val poncho = Path().apply {
                    moveTo(pos.x - 4.5f * wScale, shoulderY - 1f * hScale)
                    lineTo(pos.x + 4.5f * wScale, shoulderY - 1f * hScale)
                    lineTo(pos.x + 7.2f * wScale, hipY + 3.8f * hScale)
                    lineTo(pos.x - 7.2f * wScale, hipY + 3.8f * hScale)
                    close()
                }
                drawPath(poncho, color = shirt)
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(pos.x, shoulderY),
                    end = Offset(pos.x, hipY + 3.2f * hScale),
                    strokeWidth = 1.1f * scale
                )
            } else {
                drawRoundRect(
                    color = shirt,
                    topLeft = Offset(pos.x - 4.5f * wScale, shoulderY - 0.8f * hScale),
                    size = Size(9.0f * wScale, 12.6f * hScale),
                    cornerRadius = CornerRadius(3.8f * wScale)
                )
            }

            // Scarf neck collar
            if (accessory == SeasonAccessory.SCARF) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(pos.x - 4.8f * wScale, shoulderY - 1.4f * hScale),
                    size = Size(9.6f * wScale, 3.0f * hScale),
                    cornerRadius = CornerRadius(1.5f * wScale)
                )
            }

            // Front arm + held accessories
            val frontHand = when {
                accessory == SeasonAccessory.UMBRELLA -> Offset(shoulder.x + dir * 5.2f * wScale, shoulderY + 1.5f * hScale)
                accessory == SeasonAccessory.KITE_SPOOL -> Offset(shoulder.x + dir * 6.5f * wScale, shoulderY - 5.5f * hScale + sin(phase * 1.4f) * 1.5f * scale)
                accessory == SeasonAccessory.RAKE -> Offset(shoulder.x + dir * 6.2f * wScale, shoulderY + 4.5f * hScale + sin(phase * 2.0f) * 2f * scale)
                accessory == SeasonAccessory.TEA_MUG -> Offset(shoulder.x + dir * 5.5f * wScale, shoulderY + 1.8f * hScale)
                accessory == SeasonAccessory.ICE_CREAM_CONE -> Offset(shoulder.x + dir * 5.2f * wScale, shoulderY + 1.0f * hScale)
                locomotion == SeasonLocomotion.JUMPING -> Offset(shoulder.x + dir * 7.5f * wScale, shoulderY - 8.5f * hScale)
                else -> Offset(shoulder.x + armSwing, shoulderY + 9.2f * hScale)
            }
            drawLine(shirt, shoulder, frontHand, 2.8f * wScale, StrokeCap.Round)
            drawCircle(skin, 1.7f * wScale, frontHand)

            // Draw held accessory
            when (accessory) {
                SeasonAccessory.UMBRELLA -> drawUmbrella(
                    handPos = frontHand,
                    scale = scale,
                    canopyColor = accent,
                    tiltDeg = -dir * 8f + windShift * 9f
                )
                SeasonAccessory.RAKE -> {
                    val rakeDir = dir
                    val sweepOffset = sin(phase * 2.0f) * 5.5f * scale
                    val tip = Offset(frontHand.x + rakeDir * 9f * scale + sweepOffset, pos.y - 0.5f * scale)
                    val topHandle = Offset(frontHand.x - rakeDir * 5f * scale, frontHand.y - 7f * scale)
                    drawLine(Color(0xFF795548), topHandle, tip, 1.8f * scale, StrokeCap.Round)
                    for (t in -2..2) {
                        drawLine(
                            color = Color(0xFF5D4037),
                            start = tip,
                            end = Offset(tip.x + t * 1.8f * scale, tip.y + 2.5f * scale),
                            strokeWidth = 1.1f * scale,
                            cap = StrokeCap.Round
                        )
                    }
                }
                SeasonAccessory.TEA_MUG -> {
                    drawRoundRect(
                        color = Color(0xFFFFF8E1),
                        topLeft = Offset(frontHand.x - 1.5f * scale, frontHand.y - 3.5f * scale),
                        size = Size(3.6f * scale, 4.0f * scale),
                        cornerRadius = CornerRadius(1f * scale)
                    )
                    // Steam curl
                    val steamY = frontHand.y - 5f * scale - (abs(sin(phase * 1.3f)) * 4f * scale)
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(frontHand.x, frontHand.y - 4f * scale),
                        end = Offset(frontHand.x + sin(phase * 2f) * 2f * scale, steamY),
                        strokeWidth = 1.1f * scale,
                        cap = StrokeCap.Round
                    )
                }
                SeasonAccessory.ICE_CREAM_CONE -> {
                    val cone = Path().apply {
                        moveTo(frontHand.x - 1.8f * scale, frontHand.y - 2.5f * scale)
                        lineTo(frontHand.x + 1.8f * scale, frontHand.y - 2.5f * scale)
                        lineTo(frontHand.x, frontHand.y + 1.8f * scale)
                        close()
                    }
                    drawPath(cone, Color(0xFFD7A86E))
                    drawCircle(accent, 2.3f * scale, Offset(frontHand.x, frontHand.y - 4.0f * scale))
                }
                else -> Unit
            }

            // Head
            val headCenter = Offset(pos.x, headY)
            drawCircle(color = skin, radius = 4.9f * hScale, center = headCenter)

            // Hair / Rain hood / Hat
            when {
                accessory == SeasonAccessory.RAINCOAT -> {
                    drawArc(
                        color = shirt,
                        startAngle = 150f,
                        sweepAngle = 240f,
                        useCenter = true,
                        topLeft = Offset(headCenter.x - 5.6f * hScale, headCenter.y - 5.6f * hScale),
                        size = Size(11.2f * hScale, 11.2f * hScale)
                    )
                }
                accessory == SeasonAccessory.SUN_HAT -> {
                    drawArc(
                        color = hair,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(headCenter.x - 5.0f * hScale, headCenter.y - 5.0f * hScale),
                        size = Size(10.0f * hScale, 9.0f * hScale)
                    )
                    drawOval(
                        color = Color(0xFFFFE082),
                        topLeft = Offset(headCenter.x - 8.2f * hScale, headCenter.y - 3.6f * hScale),
                        size = Size(16.4f * hScale, 3.0f * hScale)
                    )
                    drawRoundRect(
                        color = Color(0xFFF5C15C),
                        topLeft = Offset(headCenter.x - 4.5f * hScale, headCenter.y - 6.8f * hScale),
                        size = Size(9.0f * hScale, 4.2f * hScale),
                        cornerRadius = CornerRadius(2.5f * hScale)
                    )
                }
                accessory == SeasonAccessory.CAP || appearance.hatStyle == 1 -> {
                    drawArc(
                        color = accent,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(headCenter.x - 5.1f * hScale, headCenter.y - 5.2f * hScale),
                        size = Size(10.2f * hScale, 9.4f * hScale)
                    )
                    drawLine(
                        color = accent,
                        start = Offset(headCenter.x, headCenter.y - 1.2f * hScale),
                        end = Offset(headCenter.x + dir * 7.2f * hScale, headCenter.y - 0.8f * hScale),
                        strokeWidth = 1.9f * hScale,
                        cap = StrokeCap.Round
                    )
                }
                else -> {
                    drawArc(
                        color = hair,
                        startAngle = 175f,
                        sweepAngle = 190f,
                        useCenter = true,
                        topLeft = Offset(headCenter.x - 5.2f * hScale, headCenter.y - 5.3f * hScale),
                        size = Size(10.4f * hScale, 9.4f * hScale)
                    )
                }
            }

            // Friendly eye dot
            drawCircle(
                color = Color(0xFF1F2933),
                radius = 0.85f * hScale,
                center = Offset(headCenter.x + dir * 2.1f * hScale, headCenter.y - 0.4f * hScale)
            )
        }
    }

    fun DrawScope.drawUmbrella(
        handPos: Offset,
        scale: Float,
        canopyColor: Color,
        tiltDeg: Float
    ) {
        rotate(degrees = tiltDeg, pivot = handPos) {
            val top = Offset(handPos.x, handPos.y - 21f * scale)
            // Handle shaft
            drawLine(
                color = Color(0xFF3E2723),
                start = handPos,
                end = top,
                strokeWidth = 1.6f * scale,
                cap = StrokeCap.Round
            )
            // Canopy arc
            val w = 28f * scale
            val h = 16f * scale
            val path = Path().apply {
                moveTo(top.x - w * 0.5f, top.y + 4.5f * scale)
                quadraticTo(top.x, top.y - h * 0.85f, top.x + w * 0.5f, top.y + 4.5f * scale)
                quadraticTo(top.x + w * 0.25f, top.y + 1.5f * scale, top.x, top.y + 4.5f * scale)
                quadraticTo(top.x - w * 0.25f, top.y + 1.5f * scale, top.x - w * 0.5f, top.y + 4.5f * scale)
                close()
            }
            drawPath(path, color = canopyColor)
            drawPath(
                path,
                color = Color.White.copy(alpha = 0.35f),
                style = Stroke(width = 1.0f * scale, join = StrokeJoin.Round)
            )
            // Highlight rib
            drawLine(
                color = Color.White.copy(alpha = 0.42f),
                start = Offset(top.x - 1f * scale, top.y - h * 0.25f),
                end = Offset(top.x - w * 0.22f, top.y + 2.5f * scale),
                strokeWidth = 1.2f * scale,
                cap = StrokeCap.Round
            )
        }
    }

    fun DrawScope.drawCyclist(
        pos: Offset,
        scale: Float,
        facingRight: Boolean,
        pedalPhase: Float,
        appearance: SeasonCharacterAppearance,
        bikeColor: Color
    ) {
        val dir = if (facingRight) 1f else -1f
        val wheelR = 8.5f * scale
        val rearWheel = Offset(pos.x - dir * 11f * scale, pos.y - wheelR)
        val frontWheel = Offset(pos.x + dir * 11f * scale, pos.y - wheelR)
        val crank = Offset(pos.x - dir * 1f * scale, pos.y - wheelR + 1f * scale)
        val seat = Offset(pos.x - dir * 5.5f * scale, pos.y - wheelR * 2.15f)
        val stem = Offset(pos.x + dir * 7.5f * scale, pos.y - wheelR * 2.25f)

        // Wheels
        listOf(rearWheel, frontWheel).forEach { w ->
            drawCircle(
                color = Color(0xFF263238),
                radius = wheelR,
                center = w,
                style = Stroke(width = 2.2f * scale)
            )
            for (s in 0 until 4) {
                val a = pedalPhase * 2f + s * (PI.toFloat() / 4f)
                drawLine(
                    color = Color.White.copy(alpha = 0.5f),
                    start = Offset(w.x - cos(a) * wheelR * 0.85f, w.y - sin(a) * wheelR * 0.85f),
                    end = Offset(w.x + cos(a) * wheelR * 0.85f, w.y + sin(a) * wheelR * 0.85f),
                    strokeWidth = 0.8f * scale
                )
            }
        }
        // Frame
        drawLine(bikeColor, rearWheel, crank, 2.0f * scale, StrokeCap.Round)
        drawLine(bikeColor, rearWheel, seat, 2.0f * scale, StrokeCap.Round)
        drawLine(bikeColor, seat, crank, 2.0f * scale, StrokeCap.Round)
        drawLine(bikeColor, crank, stem, 2.0f * scale, StrokeCap.Round)
        drawLine(bikeColor, seat, stem, 2.0f * scale, StrokeCap.Round)
        drawLine(bikeColor, frontWheel, stem, 2.0f * scale, StrokeCap.Round)
        // Handlebars & seat
        drawLine(Color(0xFF263238), stem, Offset(stem.x - dir * 2.5f * scale, stem.y - 2.5f * scale), 2.1f * scale, StrokeCap.Round)
        drawLine(Color(0xFF263238), Offset(seat.x - 3f * scale, seat.y), Offset(seat.x + 3f * scale, seat.y), 2.4f * scale, StrokeCap.Round)

        // Rider legs cramping pedals
        val foot = Offset(crank.x + cos(pedalPhase * 2f) * 4.5f * scale, crank.y + sin(pedalPhase * 2f) * 4.5f * scale)
        val knee = Offset(
            (seat.x + foot.x) * 0.5f + dir * 2.5f * scale,
            (seat.y + foot.y) * 0.5f - 2f * scale
        )
        drawLine(Color(appearance.bottomColor), seat, knee, 3.0f * scale, StrokeCap.Round)
        drawLine(Color(appearance.bottomColor), knee, foot, 2.8f * scale, StrokeCap.Round)
        drawCircle(Color(appearance.shoeColor), 1.9f * scale, foot)

        // Rider torso leaning forward to handlebars
        val shoulder = Offset(seat.x + dir * 5.2f * scale, seat.y - 9.5f * scale)
        drawLine(Color(appearance.shirtColor), seat, shoulder, 6.2f * scale, StrokeCap.Round)
        drawLine(Color(appearance.shirtColor), shoulder, Offset(stem.x - dir * 1f * scale, stem.y - 1.5f * scale), 2.6f * scale, StrokeCap.Round)
        val head = Offset(shoulder.x + dir * 2.0f * scale, shoulder.y - 5.2f * scale)
        drawCircle(Color(appearance.skinColor), 4.4f * scale, head)
        drawArc(
            color = Color(appearance.accentColor),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(head.x - 4.7f * scale, head.y - 4.8f * scale),
            size = Size(9.4f * scale, 8.6f * scale)
        )
    }

    fun DrawScope.drawDetailedKite(
        anchorHand: Offset,
        kitePos: Offset,
        scale: Float,
        primaryColor: Color,
        secondaryColor: Color,
        phase: Float,
        isFlying: Boolean
    ) {
        if (isFlying) {
            val midX = (anchorHand.x + kitePos.x) * 0.5f + sin(phase * 1.4f) * 6f * scale
            val midY = (anchorHand.y + kitePos.y) * 0.5f + 10f * scale
            val str = Path().apply {
                moveTo(anchorHand.x, anchorHand.y)
                quadraticTo(midX, midY, kitePos.x, kitePos.y)
            }
            drawPath(str, color = Color.White.copy(alpha = 0.72f), style = Stroke(width = 1.1f * scale))
        }
        val tilt = sin(phase * 2.1f) * 14f
        rotate(degrees = tilt, pivot = kitePos) {
            val r = 9.5f * scale
            val path1 = Path().apply {
                moveTo(kitePos.x, kitePos.y - r * 1.15f)
                lineTo(kitePos.x + r * 0.85f, kitePos.y)
                lineTo(kitePos.x, kitePos.y + r * 1.15f)
                lineTo(kitePos.x - r * 0.85f, kitePos.y)
                close()
            }
            drawPath(path1, color = primaryColor)
            val tri = Path().apply {
                moveTo(kitePos.x, kitePos.y - r * 1.15f)
                lineTo(kitePos.x + r * 0.85f, kitePos.y)
                lineTo(kitePos.x, kitePos.y)
                close()
            }
            drawPath(tri, color = secondaryColor)
            val tri2 = Path().apply {
                moveTo(kitePos.x, kitePos.y)
                lineTo(kitePos.x - r * 0.85f, kitePos.y)
                lineTo(kitePos.x, kitePos.y + r * 1.15f)
                close()
            }
            drawPath(tri2, color = secondaryColor)
            drawLine(
                color = Color.White.copy(alpha = 0.75f),
                start = Offset(kitePos.x, kitePos.y - r * 1.1f),
                end = Offset(kitePos.x, kitePos.y + r * 1.1f),
                strokeWidth = 0.9f * scale
            )
            // Flowing bowed tail
            val tail = Path().apply {
                moveTo(kitePos.x, kitePos.y + r * 1.1f)
                cubicTo(
                    kitePos.x - 5f * scale, kitePos.y + r * 1.7f + sin(phase * 3f) * 3f * scale,
                    kitePos.x + 5f * scale, kitePos.y + r * 2.2f - sin(phase * 3f) * 3f * scale,
                    kitePos.x + sin(phase * 2.5f) * 4f * scale, kitePos.y + r * 2.9f
                )
            }
            drawPath(tail, color = secondaryColor, style = Stroke(width = 1.5f * scale, cap = StrokeCap.Round))
        }
    }

    fun DrawScope.drawIceCreamCart(
        pos: Offset,
        scale: Float,
        facingRight: Boolean,
        wheelPhase: Float
    ) {
        val dir = if (facingRight) 1f else -1f
        // Cart body
        drawRoundRect(
            color = Color(0xFFFFF8E1),
            topLeft = Offset(pos.x - 16f * scale, pos.y - 21f * scale),
            size = Size(32f * scale, 16f * scale),
            cornerRadius = CornerRadius(3f * scale)
        )
        // Pastel stripe accent
        drawRect(
            color = Color(0xFFF48FB1),
            topLeft = Offset(pos.x - 16f * scale, pos.y - 14f * scale),
            size = Size(32f * scale, 4f * scale)
        )
        // Poles + striped canopy
        drawLine(Color(0xFF8D6E63), Offset(pos.x - 13f * scale, pos.y - 21f * scale), Offset(pos.x - 13f * scale, pos.y - 36f * scale), 2f * scale)
        drawLine(Color(0xFF8D6E63), Offset(pos.x + 13f * scale, pos.y - 21f * scale), Offset(pos.x + 13f * scale, pos.y - 36f * scale), 2f * scale)
        for (i in 0 until 5) {
            drawRect(
                color = if (i % 2 == 0) Color(0xFFEF5350) else Color.White,
                topLeft = Offset(pos.x - 18f * scale + i * 7.2f * scale, pos.y - 41f * scale),
                size = Size(7.2f * scale, 6.5f * scale)
            )
        }
        // Decorative ice cream cone sign
        val coneX = pos.x + dir * 2f * scale
        drawCircle(Color(0xFFFFCC80), 3.0f * scale, Offset(coneX, pos.y - 45f * scale))
        drawCircle(Color(0xFFF48FB1), 2.8f * scale, Offset(coneX, pos.y - 48f * scale))
        // Push handle
        drawLine(
            Color(0xFF5D4037),
            Offset(pos.x - dir * 16f * scale, pos.y - 18f * scale),
            Offset(pos.x - dir * 24f * scale, pos.y - 22f * scale),
            2.1f * scale,
            StrokeCap.Round
        )
        // Wheels
        val lw = Offset(pos.x - 10f * scale, pos.y - 5f * scale)
        val rw = Offset(pos.x + 10f * scale, pos.y - 5f * scale)
        listOf(lw, rw).forEach { w ->
            drawCircle(Color(0xFF37474F), 5.2f * scale, w)
            drawCircle(Color(0xFFECEFF1), 2.4f * scale, w)
            val a = wheelPhase * 2.5f
            drawLine(
                Color(0xFF37474F),
                Offset(w.x - cos(a) * 4f * scale, w.y - sin(a) * 4f * scale),
                Offset(w.x + cos(a) * 4f * scale, w.y + sin(a) * 4f * scale),
                1.0f * scale
            )
        }
    }

    fun DrawScope.drawFootball(center: Offset, radius: Float, spinRad: Float) {
        drawCircle(Color.White, radius, center)
        drawCircle(Color(0xFF212121), radius, center, style = Stroke(width = 1.0f))
        for (i in 0 until 3) {
            val a = spinRad + i * (2f * PI.toFloat() / 3f)
            drawCircle(
                color = Color(0xFF212121),
                radius = radius * 0.28f,
                center = Offset(center.x + cos(a) * radius * 0.48f, center.y + sin(a) * radius * 0.48f)
            )
        }
    }

    fun DrawScope.drawFishingSetup(
        handPos: Offset,
        bobberPos: Offset,
        facingRight: Boolean,
        scale: Float,
        caughtFishProgress: Float,
        bucketPos: Offset,
        fishCount: Int
    ) {
        val dir = if (facingRight) 1f else -1f
        val rodTip = Offset(handPos.x + dir * 24f * scale, handPos.y - 16f * scale + (if (caughtFishProgress > 0f) -sin(caughtFishProgress * PI.toFloat()) * 4f * scale else 0f))
        val rodPath = Path().apply {
            moveTo(handPos.x, handPos.y)
            quadraticTo(handPos.x + dir * 14f * scale, handPos.y - 14f * scale, rodTip.x, rodTip.y)
        }
        drawPath(rodPath, Color(0xFF5D4037), style = Stroke(width = 2.0f * scale, cap = StrokeCap.Round))

        val lineTarget = if (caughtFishProgress > 0f) {
            Offset(
                bobberPos.x + (bucketPos.x - bobberPos.x) * caughtFishProgress,
                bobberPos.y - sin(caughtFishProgress * PI.toFloat()) * 24f * scale
            )
        } else bobberPos

        drawLine(
            color = Color.White.copy(alpha = 0.72f),
            start = rodTip,
            end = lineTarget,
            strokeWidth = 0.9f * scale
        )
        // Bobber
        drawCircle(Color(0xFFEF5350), 2.2f * scale, lineTarget)
        drawCircle(Color.White, 1.1f * scale, Offset(lineTarget.x, lineTarget.y - 0.8f * scale))

        // Jumping caught fish
        if (caughtFishProgress in 0.05f..0.95f) {
            drawSimpleFish(lineTarget, scale * 1.1f, Color(0xFF4FC3F7), Color(0xFFFFB74D))
        }

        // Storage bucket
        val bw = 11f * scale
        val bh = 10f * scale
        val bPath = Path().apply {
            moveTo(bucketPos.x - bw * 0.5f, bucketPos.y - bh)
            lineTo(bucketPos.x + bw * 0.5f, bucketPos.y - bh)
            lineTo(bucketPos.x + bw * 0.38f, bucketPos.y)
            lineTo(bucketPos.x - bw * 0.38f, bucketPos.y)
            close()
        }
        drawPath(bPath, Color(0xFF1976D2))
        drawOval(
            color = Color(0xFF64B5F6),
            topLeft = Offset(bucketPos.x - bw * 0.46f, bucketPos.y - bh - 1.6f * scale),
            size = Size(bw * 0.92f, 3.2f * scale)
        )
        if (fishCount > 0) {
            drawSimpleFish(Offset(bucketPos.x, bucketPos.y - bh - 2.2f * scale), scale * 0.72f, Color(0xFFFFB74D), Color(0xFFFF7043))
        }
    }

    private fun DrawScope.drawSimpleFish(center: Offset, scale: Float, bodyColor: Color, finColor: Color) {
        drawOval(
            color = bodyColor,
            topLeft = Offset(center.x - 5.2f * scale, center.y - 2.6f * scale),
            size = Size(10.4f * scale, 5.2f * scale)
        )
        val tail = Path().apply {
            moveTo(center.x - 4.5f * scale, center.y)
            lineTo(center.x - 8.2f * scale, center.y - 2.8f * scale)
            lineTo(center.x - 8.2f * scale, center.y + 2.8f * scale)
            close()
        }
        drawPath(tail, finColor)
        drawCircle(Color(0xFF1A1A2E), 0.75f * scale, Offset(center.x + 2.8f * scale, center.y - 0.6f * scale))
    }

    fun DrawScope.drawButterfly(center: Offset, scale: Float, wingPhase: Float, color: Color) {
        val flap = abs(sin(wingPhase)) * 0.85f + 0.15f
        val rw = 5.5f * scale * flap
        val rh = 4.2f * scale
        drawOval(color.copy(alpha = 0.88f), Offset(center.x - rw, center.y - rh), Size(rw, rh * 1.4f))
        drawOval(color.copy(alpha = 0.88f), Offset(center.x, center.y - rh), Size(rw, rh * 1.4f))
        drawLine(Color(0xFF263238), Offset(center.x, center.y - 2.5f * scale), Offset(center.x, center.y + 3.2f * scale), 1.1f * scale)
    }

    fun DrawScope.drawSoaringBird(center: Offset, scale: Float, wingPhase: Float, color: Color) {
        val flap = sin(wingPhase) * 4.5f * scale
        val p = Path().apply {
            moveTo(center.x - 8f * scale, center.y - flap)
            quadraticTo(center.x - 3.5f * scale, center.y - 3f * scale, center.x, center.y)
            quadraticTo(center.x + 3.5f * scale, center.y - 3f * scale, center.x + 8f * scale, center.y - flap)
        }
        drawPath(p, color = color, style = Stroke(width = 1.6f * scale, cap = StrokeCap.Round))
    }

    fun DrawScope.drawPaperBoat(center: Offset, scale: Float, color: Color, tiltDeg: Float) {
        rotate(degrees = tiltDeg, pivot = center) {
            val w = 16f * scale
            val h = 7.5f * scale
            val hull = Path().apply {
                moveTo(center.x - w * 0.5f, center.y - h * 0.2f)
                lineTo(center.x + w * 0.5f, center.y - h * 0.2f)
                lineTo(center.x + w * 0.30f, center.y + h * 0.45f)
                lineTo(center.x - w * 0.30f, center.y + h * 0.45f)
                close()
            }
            val sail = Path().apply {
                moveTo(center.x - w * 0.22f, center.y - h * 0.2f)
                lineTo(center.x, center.y - h * 1.15f)
                lineTo(center.x + w * 0.22f, center.y - h * 0.2f)
                close()
            }
            drawPath(hull, color)
            drawPath(sail, color.copy(alpha = 0.92f))
            drawPath(hull, Color.Black.copy(alpha = 0.16f), style = Stroke(width = 0.9f * scale))
            drawPath(sail, Color.Black.copy(alpha = 0.16f), style = Stroke(width = 0.9f * scale))
        }
    }

    fun DrawScope.drawFrog(pos: Offset, scale: Float, facingRight: Boolean, hopLift: Float, croakPulse: Float) {
        val dir = if (facingRight) 1f else -1f
        val p = Offset(pos.x, pos.y - hopLift)
        // Shadow
        drawOval(
            color = Color.Black.copy(alpha = 0.18f),
            topLeft = Offset(pos.x - 5f * scale, pos.y - 1.5f * scale),
            size = Size(10f * scale, 3f * scale)
        )
        // Back legs
        drawLine(Color(0xFF2E7D32), Offset(p.x - dir * 3f * scale, p.y - 1f * scale), Offset(p.x - dir * 6.5f * scale, p.y + hopLift * 0.25f), 2.3f * scale, StrokeCap.Round)
        // Body
        drawOval(Color(0xFF43A047), Offset(p.x - 5.5f * scale, p.y - 6.2f * scale), Size(11f * scale, 6.2f * scale))
        // Croaking throat puff
        if (croakPulse > 0.05f) {
            drawCircle(
                color = Color(0xFFFFF59D).copy(alpha = 0.85f),
                radius = (2.2f + croakPulse * 2.2f) * scale,
                center = Offset(p.x + dir * 4.5f * scale, p.y - 2.2f * scale)
            )
        }
        // Bulging golden eye
        drawCircle(Color(0xFFFFEE58), 1.9f * scale, Offset(p.x + dir * 2.8f * scale, p.y - 6.0f * scale))
        drawCircle(Color(0xFF1B5E20), 0.9f * scale, Offset(p.x + dir * 3.1f * scale, p.y - 6.0f * scale))
    }

    fun DrawScope.drawAutumnLeaf(center: Offset, size: Float, rotationDeg: Float, color: Color) {
        rotate(degrees = rotationDeg, pivot = center) {
            val path = Path().apply {
                moveTo(center.x, center.y - size)
                lineTo(center.x + size * 0.45f, center.y - size * 0.25f)
                lineTo(center.x + size * 0.95f, center.y - size * 0.1f)
                lineTo(center.x + size * 0.35f, center.y + size * 0.45f)
                lineTo(center.x + size * 0.15f, center.y + size * 0.95f)
                lineTo(center.x, center.y + size * 0.65f)
                lineTo(center.x - size * 0.15f, center.y + size * 0.95f)
                lineTo(center.x - size * 0.35f, center.y + size * 0.45f)
                lineTo(center.x - size * 0.95f, center.y - size * 0.1f)
                lineTo(center.x - size * 0.45f, center.y - size * 0.25f)
                close()
            }
            drawPath(path, color = color)
        }
    }

    fun DrawScope.drawLightningBolt(startX: Float, height: Float, alpha: Float) {
        if (alpha <= 0.02f) return
        val path = Path().apply {
            moveTo(startX, 0f)
            lineTo(startX - 10f, height * 0.22f)
            lineTo(startX + 7f, height * 0.30f)
            lineTo(startX - 14f, height * 0.56f)
            lineTo(startX + 4f, height * 0.62f)
            lineTo(startX - 8f, height * 0.88f)
        }
        drawPath(path, Color(0xFFB3E5FC).copy(alpha = alpha * 0.5f), style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Color.White.copy(alpha = alpha), style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
