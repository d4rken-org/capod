package eu.darken.capod.main.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.cards.CUSTOM_EQ_NEUTRAL

/**
 * Response curve through the three bands (`0..100`, 50 neutral) against a dashed zero line. A band
 * at 0 or 100 touches the bottom or top edge. [isActive] false draws it flat and muted, as for an
 * equalizer that is switched off.
 */
@Composable
fun EqCurve(
    low: Int,
    mid: Int,
    high: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val lineColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val zeroColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val bands = if (isActive) listOf(low, mid, high) else List(3) { CUSTOM_EQ_NEUTRAL }

    Canvas(modifier = modifier) {
        val dotRadius = 3.5.dp.toPx()
        val inset = dotRadius + 1.dp.toPx()
        val centerY = size.height / 2f
        val amplitude = centerY - inset
        val points = bands.mapIndexed { index, value ->
            val x = inset + (size.width - 2 * inset) * index / 2f
            val y = centerY - (value - CUSTOM_EQ_NEUTRAL) / CUSTOM_EQ_NEUTRAL.toFloat() * amplitude
            Offset(x, y)
        }

        drawLine(
            color = zeroColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
        )

        val curve = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                val from = points[i - 1]
                val to = points[i]
                val midX = (from.x + to.x) / 2f
                cubicTo(midX, from.y, midX, to.y, to.x, to.y)
            }
        }
        if (isActive) {
            val area = Path().apply {
                addPath(curve)
                lineTo(points.last().x, centerY)
                lineTo(points.first().x, centerY)
                close()
            }
            drawPath(area, color = lineColor.copy(alpha = 0.22f))
        }
        drawPath(curve, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        points.forEach { drawCircle(color = lineColor, radius = dotRadius, center = it) }
    }
}

@Preview2
@Composable
private fun EqCurvePreview() = PreviewWrapper {
    Row {
        EqCurve(low = 70, mid = 45, high = 60, isActive = true, modifier = Modifier.width(140.dp).height(44.dp))
        EqCurve(low = 70, mid = 45, high = 60, isActive = false, modifier = Modifier.width(140.dp).height(44.dp))
    }
}
