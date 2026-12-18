package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.FrauncesFontFamily

@Composable
fun PaperlyLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Dakhale logo" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.24f

        // Burnt-orange gradient rounded square matching uploaded Dakhale icon
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFD9642A), BurntOrange, Color(0xFFA63708)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )

        // Rounded white page silhouette with folded top-right corner
        val pLeft = w * 0.23f
        val pTop = h * 0.165f
        val pRight = w * 0.77f
        val pBottom = h * 0.835f
        val pageW = pRight - pLeft
        val fold = pageW * 0.30f
        val pageCorner = pageW * 0.12f

        val pagePath = Path().apply {
            moveTo(pLeft + pageCorner, pTop)
            lineTo(pRight - fold, pTop)
            lineTo(pRight, pTop + fold)
            lineTo(pRight, pBottom - pageCorner)
            quadraticTo(pRight, pBottom, pRight - pageCorner, pBottom)
            lineTo(pLeft + pageCorner, pBottom)
            quadraticTo(pLeft, pBottom, pLeft, pBottom - pageCorner)
            lineTo(pLeft, pTop + pageCorner)
            quadraticTo(pLeft, pTop, pLeft + pageCorner, pTop)
            close()
        }
        drawPath(pagePath, color = Color.White)

        // Light-peach folded top-right corner
        val foldPath = Path().apply {
            moveTo(pRight - fold, pTop)
            lineTo(pRight, pTop + fold)
            lineTo(pRight - fold, pTop + fold)
            close()
        }
        drawPath(foldPath, color = Color(0xFFF7B189))

        // Rounded-sans bold burnt-orange 'D' centered inside the white sheet
        val dLeft = pLeft + pageW * 0.175f
        val dTop = pTop + (pBottom - pTop) * 0.26f
        val dW = pageW * 0.62f
        val dH = (pBottom - pTop) * 0.57f
        val dStroke = dW * 0.27f
        val dOuterRadius = dH * 0.48f
        val outerD = Path().apply {
            moveTo(dLeft + dW * 0.12f, dTop)
            lineTo(dLeft + dW * 0.45f, dTop)
            cubicTo(
                dLeft + dW * 0.86f, dTop,
                dLeft + dW, dTop + dH * 0.18f,
                dLeft + dW, dTop + dH * 0.5f
            )
            cubicTo(
                dLeft + dW, dTop + dH * 0.82f,
                dLeft + dW * 0.86f, dTop + dH,
                dLeft + dW * 0.45f, dTop + dH
            )
            lineTo(dLeft + dW * 0.12f, dTop + dH)
            quadraticTo(dLeft, dTop + dH, dLeft, dTop + dH - dW * 0.12f)
            lineTo(dLeft, dTop + dW * 0.12f)
            quadraticTo(dLeft, dTop, dLeft + dW * 0.12f, dTop)
            close()
        }
        drawPath(outerD, color = BurntOrange)

        val innerL = dLeft + dStroke
        val innerT = dTop + dStroke
        val innerB = dTop + dH - dStroke
        val innerR = dLeft + dW - dStroke
        val innerD = Path().apply {
            moveTo(innerL, innerT)
            lineTo(dLeft + dW * 0.45f, innerT)
            cubicTo(
                innerR - dOuterRadius * 0.04f, innerT,
                innerR, dTop + dH * 0.28f,
                innerR, dTop + dH * 0.5f
            )
            cubicTo(
                innerR, dTop + dH * 0.72f,
                innerR - dOuterRadius * 0.04f, innerB,
                dLeft + dW * 0.45f, innerB
            )
            lineTo(innerL, innerB)
            close()
        }
        drawPath(innerD, color = Color.White)
    }
}

@Composable
fun PaperlyWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp
) {
    Row(
        modifier = modifier.semantics { contentDescription = "Dakhale" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Stylized folded-corner "D"
        Box(contentAlignment = Alignment.Center) {
            val boxSize = (fontSize.value * 1.18f).dp
            Canvas(modifier = Modifier.size(boxSize)) {
                val w = size.width
                val h = size.height
                val fold = w * 0.28f
                val bg = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w - fold, 0f)
                    lineTo(w, fold)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(bg, color = BurntOrange)
                val corner = Path().apply {
                    moveTo(w - fold, 0f)
                    lineTo(w - fold, fold)
                    lineTo(w, fold)
                    close()
                }
                drawPath(corner, color = Color(0xFFFADCD0))
            }
            Text(
                text = "D",
                fontFamily = FrauncesFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = Color.White,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        Text(
            text = "akhale",
            fontFamily = FrauncesFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun SnapwispAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Snapwisp app icon" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.24f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0EA5E9), Color(0xFF4F46E5)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )

        // Inner viewfinder frame
        val frameStroke = Stroke(width = w * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = Offset(w * 0.21f, h * 0.24f),
            size = Size(w * 0.58f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = frameStroke
        )

        // Glowing wisp spark in center
        val cx = w * 0.50f
        val cy = h * 0.50f
        val sr = w * 0.155f
        val inner = sr * 0.30f
        val wisp = Path().apply {
            moveTo(cx, cy - sr)
            lineTo(cx + inner, cy - inner)
            lineTo(cx + sr, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, cy + sr)
            lineTo(cx - inner, cy + inner)
            lineTo(cx - sr, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        drawPath(wisp, color = Color(0xFFE0F2FE))
        drawCircle(
            color = Color.White,
            radius = w * 0.045f,
            center = Offset(w * 0.78f, h * 0.22f)
        )
    }
}

@Composable
fun DhaariAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Dhaari app icon" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.24f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF10B981), Color(0xFF047857)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )

        // Winding pathway ("Dhaari") curve
        val pathCurve = Path().apply {
            moveTo(w * 0.24f, h * 0.76f)
            cubicTo(
                w * 0.24f, h * 0.48f,
                w * 0.72f, h * 0.58f,
                w * 0.68f, h * 0.28f
            )
        }
        drawPath(
            path = pathCurve,
            color = Color.White,
            style = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Destination beacon at top-right & start node at bottom-left
        drawCircle(
            color = Color(0xFFFDE68A),
            radius = w * 0.095f,
            center = Offset(w * 0.68f, h * 0.25f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = w * 0.06f,
            center = Offset(w * 0.24f, h * 0.76f)
        )
    }
}

@Composable
fun AdminPortfolioAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "uniqueprince02 apps icon" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.24f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF334155), Color(0xFF1E293B)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )

        val tile = w * 0.22f
        val gap = w * 0.08f
        val start = w * 0.24f
        val tileCorner = CornerRadius(w * 0.07f, w * 0.07f)

        drawRoundRect(
            color = Color.White,
            topLeft = Offset(start, start),
            size = Size(tile, tile),
            cornerRadius = tileCorner
        )
        drawRoundRect(
            color = Color(0xFF38BDF8),
            topLeft = Offset(start + tile + gap, start),
            size = Size(tile, tile),
            cornerRadius = tileCorner
        )
        drawRoundRect(
            color = Color(0xFF34D399),
            topLeft = Offset(start, start + tile + gap),
            size = Size(tile, tile),
            cornerRadius = tileCorner
        )
        drawRoundRect(
            color = BurntOrange,
            topLeft = Offset(start + tile + gap, start + tile + gap),
            size = Size(tile, tile),
            cornerRadius = tileCorner
        )
    }
}
