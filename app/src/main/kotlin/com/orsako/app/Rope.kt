package com.orsako.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val Strand = Color(0xFF6A6399)

/** A rope of two strands. Where nothing is known, only the outline of a rope. */
fun DrawScope.rope(path: Path, thick: Float = 7.dp.toPx(), color: Color = Snow, unsure: Boolean = false) {
    if (unsure) {
        drawPath(path, color, style = Stroke(thick * 0.5f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thick * 0.2f, thick * 1.6f))))
        return
    }
    drawPath(path, color, style = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (color == Snow) drawPath(path, Strand, style = Stroke(thick * 0.34f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thick * 0.75f, thick * 1.15f))))
}

/** The loose threads of a rope that broke. */
fun DrawScope.frayed(at: Offset, down: Float) {
    for (side in listOf(-1f, -0.15f, 0.8f)) drawLine(Snow, at, at + Offset(side * down * 0.62f, down * (1f - 0.2f * side * side)), 2.dp.toPx(), StrokeCap.Round)
}

/** From one point to the next without a corner and without going past either of them. */
fun smooth(points: List<Offset>) = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x, points[0].y)
    for ((a, b) in points.zipWithNext()) {
        val half = (a.x + b.x) / 2
        cubicTo(half, a.y, half, b.y, b.x, b.y)
    }
}

/** The shape of a luggage tag, with its hole at the top. */
class Tag(private val corner: Float = 26f, private val hole: Boolean = true) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val cut = corner.dp.toPx()
        val r = 16.dp.toPx()
        val body = Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, cut * 0.8f)
            lineTo(size.width, size.height - r)
            quadraticTo(size.width, size.height, size.width - r, size.height)
            lineTo(r, size.height)
            quadraticTo(0f, size.height, 0f, size.height - r)
            lineTo(0f, cut * 0.8f)
            close()
        }
        if (!hole) return Outline.Generic(body)
        val ring = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(size.width / 2, 16.dp.toPx()), 6.dp.toPx())) }
        Outline.Generic(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, body, ring))
    }
}

/** The last periods as a small piece of rope. */
@Composable
fun Thread(values: List<Double>, color: Color, modifier: Modifier) {
    val seen = remember(values) { values.takeLast(12) }
    Canvas(modifier) {
        if (seen.size < 2) return@Canvas
        val low = seen.min()
        val span = (seen.max() - low).takeIf { it > 0 } ?: 1.0
        val edge = 5.dp.toPx()
        val points = seen.mapIndexed { i, v -> Offset(edge + (size.width - 2 * edge) * i / (seen.size - 1), size.height - edge - ((v - low) / span).toFloat() * (size.height - 2 * edge)) }
        drawPath(smooth(points), color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 5.dp.toPx(), points.last())
    }
}
