package eu.darken.capod.main.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.cards.CUSTOM_EQ_NEUTRAL
import kotlin.math.roundToInt

private val TrackWidth = 44.dp
private val TouchSlack = 12.dp
private val KnobHeight = 8.dp
private val FaderHeight = 220.dp

/**
 * Three vertical bipolar faders with the response curve drawn through their knobs. Levels are
 * `0..100` with 50 neutral; a drag only reports its final level, so one gesture is one write.
 * Bands always run low to high from left to right, like a frequency axis, also in RTL locales.
 * Only the area around each track takes drags, so the gaps between them still scroll the page.
 */
@Composable
fun EqFaders(
    levels: List<Int>,
    names: List<String>,
    enabled: Boolean,
    active: Boolean,
    onLevelChange: (band: Int, level: Int) -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
) {
    val latestLevels by rememberUpdatedState(levels)
    val currentOnLevelChange by rememberUpdatedState(onLevelChange)
    // Live positions of bands under a finger, keyed by band. Not keyed on [levels]: the drag
    // coroutines outlive level changes and must keep writing to the state that is drawn.
    var drags by remember { mutableStateOf<Map<Int, Float>>(emptyMap()) }
    val shown = levels.mapIndexed { band, level ->
        drags[band]?.roundToInt()?.coerceIn(0, 100) ?: level
    }

    val boost = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val cut = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val zero = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    val knob = MaterialTheme.colorScheme.onSurface

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.alpha(if (active && !dimmed) 1f else 0.5f)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                shown.forEach { level ->
                    val offset = level - CUSTOM_EQ_NEUTRAL
                    Text(
                        text = formatOffset(offset),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            offset > 0 -> boost
                            offset < 0 -> cut
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .height(FaderHeight),
            ) {
                Row(modifier = Modifier.matchParentSize()) {
                    shown.forEachIndexed { band, level ->
                        val offset = level - CUSTOM_EQ_NEUTRAL
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(TrackWidth + TouchSlack * 2)
                                    .fillMaxHeight()
                                    .semantics {
                                        contentDescription = names[band]
                                        stateDescription = formatOffset(offset)
                                        progressBarRangeInfo = ProgressBarRangeInfo(level.toFloat(), 0f..100f, steps = 99)
                                        if (enabled) {
                                            setProgress { target ->
                                                val next = target.roundToInt().coerceIn(0, 100)
                                                if (next != latestLevels[band]) currentOnLevelChange(band, next)
                                                true
                                            }
                                        } else {
                                            disabled()
                                        }
                                    }
                                    .pointerInput(enabled, band) {
                                        if (!enabled) return@pointerInput
                                        val usable = size.height - 2 * KnobHeight.toPx()
                                        try {
                                            detectVerticalDragGestures(
                                                onDragStart = { drags = drags + (band to latestLevels[band].toFloat()) },
                                                onDragEnd = {
                                                    val committed = drags[band]?.roundToInt()?.coerceIn(0, 100)
                                                    drags = drags - band
                                                    if (committed != null && committed != latestLevels[band]) {
                                                        currentOnLevelChange(band, committed)
                                                    }
                                                },
                                                onDragCancel = { drags = drags - band },
                                            ) { change, dragAmount ->
                                                val current = drags[band] ?: return@detectVerticalDragGestures
                                                change.consume()
                                                val next = (current - dragAmount / usable * 100f).coerceIn(0f, 100f)
                                                drags = drags + (band to next)
                                            }
                                        } finally {
                                            drags = drags - band
                                        }
                                    }
                                    .drawBehind {
                                        drawTrack(level = level, track = track, zero = zero, fill = if (offset >= 0) boost else cut)
                                    },
                            )
                        }
                    }
                }
                Canvas(modifier = Modifier.matchParentSize()) {
                    val inset = KnobHeight.toPx()
                    val points = shown.mapIndexed { band, level ->
                        Offset(
                            x = size.width * (band + 0.5f) / shown.size,
                            y = inset + (1f - level / 100f) * (size.height - 2 * inset),
                        )
                    }
                    val curve = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            val midX = (points[i - 1].x + points[i].x) / 2f
                            cubicTo(midX, points[i - 1].y, midX, points[i].y, points[i].x, points[i].y)
                        }
                    }
                    drawPath(curve, color = boost.copy(alpha = 0.7f), style = Stroke(width = 2.5.dp.toPx()))
                    val knobWidth = (TrackWidth - 8.dp).toPx()
                    points.forEach { center ->
                        drawRoundRect(
                            color = knob,
                            topLeft = Offset(center.x - knobWidth / 2f, center.y - inset / 2f),
                            size = Size(knobWidth, inset),
                            cornerRadius = CornerRadius(inset / 2f),
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                names.forEach { name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTrack(level: Int, track: Color, zero: Color, fill: Color) {
    val trackWidth = TrackWidth.toPx()
    val left = (size.width - trackWidth) / 2f
    val radius = CornerRadius(trackWidth / 2f)
    drawRoundRect(color = track, topLeft = Offset(left, 0f), size = Size(trackWidth, size.height), cornerRadius = radius)

    val inset = KnobHeight.toPx()
    val centerY = size.height / 2f
    val levelY = inset + (1f - level / 100f) * (size.height - 2 * inset)
    val top = minOf(centerY, levelY)
    val bottom = maxOf(centerY, levelY)
    if (bottom > top) {
        val trackShape = Path().apply {
            addRoundRect(RoundRect(left, 0f, left + trackWidth, size.height, radius))
        }
        clipPath(trackShape) {
            drawRect(color = fill, topLeft = Offset(left, top), size = Size(trackWidth, bottom - top))
        }
    }
    drawLine(
        color = zero,
        start = Offset(left + 6.dp.toPx(), centerY),
        end = Offset(left + trackWidth - 6.dp.toPx(), centerY),
        strokeWidth = 2.dp.toPx(),
    )
}

private fun formatOffset(offset: Int): String = when {
    offset > 0 -> "+$offset"
    offset < 0 -> "−${-offset}"
    else -> "0"
}

private val previewNames = listOf("Bass", "Mids", "Treble")

@Preview2
@Composable
private fun EqFadersPreview() = PreviewWrapper {
    EqFaders(
        levels = listOf(98, 45, 60),
        names = previewNames,
        enabled = true,
        active = true,
        onLevelChange = { _, _ -> },
        modifier = Modifier.padding(16.dp),
    )
}

@Preview2
@Composable
private fun EqFadersOffPreview() = PreviewWrapper {
    EqFaders(
        levels = listOf(70, 45, 60),
        names = previewNames,
        enabled = false,
        active = false,
        onLevelChange = { _, _ -> },
        modifier = Modifier.padding(16.dp),
    )
}
