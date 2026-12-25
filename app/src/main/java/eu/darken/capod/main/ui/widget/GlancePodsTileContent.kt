package eu.darken.capod.main.ui.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import eu.darken.capod.R
import eu.darken.capod.main.ui.MainActivity

private const val PAGE_BATTERY = 1L
private const val PAGE_NOISE = 2L

/** Two full-height pages in a scrolling list: pods with battery, then noise control. */
@Composable
internal fun GlancePodsTileContent(
    state: PodsTileRenderState,
    size: DpSize,
    context: Context,
    appWidgetId: Int,
) {
    val openApp = GlanceModifier.clickable(
        actionStartActivity(
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )
    )

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(tileColor(state.bgColor))
            .cornerRadius(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            is PodsTileRenderState.Message -> Box(
                modifier = openApp.fillMaxSize().padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = state.text, style = tileText(state.fgColor))
            }

            is PodsTileRenderState.Away -> Box(
                modifier = openApp.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val side = min(size.width, size.height) * 0.8f
                Image(
                    provider = ImageProvider(dimmedPods(context, state.podsIcon, side)),
                    contentDescription = state.label,
                    modifier = GlanceModifier.size(side),
                )
            }

            is PodsTileRenderState.Case -> CasePage(state, size, context, openApp)

            is PodsTileRenderState.Live -> if (state.noise == null) {
                BatteryPage(state, size, context, openApp, showDots = false)
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    item(itemId = PAGE_BATTERY) {
                        BatteryPage(state, size, context, openApp, showDots = true)
                    }
                    item(itemId = PAGE_NOISE) {
                        NoisePage(state.noise, state.fgColor, size, appWidgetId)
                    }
                }
            }
        }
    }
}

@Composable
private fun CasePage(
    state: PodsTileRenderState.Case,
    size: DpSize,
    context: Context,
    openApp: GlanceModifier,
) {
    val density = context.resources.displayMetrics.density
    val pitch = 2.dp
    val columns = DotMatrixText.columns(state.battery).coerceAtLeast(1)
    val layoutRes = when (state.pose) {
        PodsTileCase.OPEN -> R.layout.pods_tile_case_open
        PodsTileCase.CLOSED -> R.layout.pods_tile_case_closed
    }
    val artwork = RemoteViews(context.packageName, layoutRes).apply {
        if (state.pose == PodsTileCase.OPEN) {
            setViewVisibility(R.id.pods_tile_bud_left, if (state.leftInside) View.VISIBLE else View.INVISIBLE)
            setViewVisibility(R.id.pods_tile_bud_right, if (state.rightInside) View.VISIBLE else View.INVISIBLE)
        }
    }

    Column(
        modifier = openApp.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = GlanceModifier.size(min(size.width, size.height) * 0.6f)) {
            AndroidRemoteViews(remoteViews = artwork)
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        Image(
            provider = ImageProvider(DotMatrixText.render(state.battery, pitch.value * density, state.fgColor)),
            contentDescription = "${state.label}: ${state.battery}",
            modifier = GlanceModifier.width(pitch * columns).height(pitch * 7),
        )
    }
}

@Composable
private fun BatteryPage(
    state: PodsTileRenderState.Live,
    size: DpSize,
    context: Context,
    openApp: GlanceModifier,
    showDots: Boolean,
) {
    val density = context.resources.displayMetrics.density
    val text = state.batteries.joinToString("  ")
    // Shrinks on narrow tiles, where "100%  100%  100%" would otherwise be cut off.
    val columns = DotMatrixText.columns(text).coerceAtLeast(1)
    val pitch = min((size.width - 28.dp) / columns, 1.6.dp).coerceAtLeast(0.6.dp)

    Box(modifier = openApp.fillMaxWidth().height(size.height)) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(state.podsIcon),
                contentDescription = state.label,
                modifier = GlanceModifier.size(min(size.width, size.height) * 0.56f),
            )
            Spacer(modifier = GlanceModifier.height(min(size.height * 0.05f, 10.dp)))
            Image(
                provider = ImageProvider(DotMatrixText.render(text, pitch.value * density, state.fgColor)),
                contentDescription = state.batteries.joinToString(),
                modifier = GlanceModifier.width(pitch * columns).height(pitch * 7),
            )
        }
        if (showDots) PageDots(activePage = 0, color = state.fgColor)
    }
}

@Composable
private fun NoisePage(
    noise: PodsTileRenderState.Noise,
    fgColor: Int,
    size: DpSize,
    appWidgetId: Int,
) {
    val circle = min(min(size.width, size.height) * 0.37f, 72.dp)
    val tint = if (noise.next == null) ColorUtils.setAlphaComponent(fgColor, 110) else fgColor
    val click = noise.next?.let { next ->
        GlanceModifier.clickable(
            actionRunCallback<AncModeActionCallback>(
                actionParametersOf(
                    AncModeActionCallback.ANC_MODE_KEY to next.name,
                    AncModeActionCallback.WIDGET_ID_KEY to appWidgetId,
                )
            )
        )
    } ?: GlanceModifier

    Box(modifier = GlanceModifier.fillMaxWidth().height(size.height)) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = click
                    .size(circle)
                    .background(tileColor(ColorUtils.setAlphaComponent(fgColor, 24)))
                    .cornerRadius(circle / 2),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(noise.icon),
                    contentDescription = noise.label,
                    modifier = GlanceModifier.size(circle * 0.5f),
                    colorFilter = ColorFilter.tint(tileColor(tint)),
                )
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            Text(text = noise.label, style = tileText(fgColor), maxLines = 1)
        }
        PageDots(activePage = 1, color = fgColor)
    }
}

@Composable
private fun PageDots(activePage: Int, color: Int) {
    Box(
        modifier = GlanceModifier.fillMaxSize().padding(end = 8.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column {
            repeat(2) { page ->
                if (page > 0) Spacer(modifier = GlanceModifier.height(5.dp))
                val alpha = if (page == activePage) 255 else 90
                Spacer(
                    modifier = GlanceModifier
                        .size(4.dp)
                        .background(tileColor(ColorUtils.setAlphaComponent(color, alpha)))
                        .cornerRadius(2.dp),
                )
            }
        }
    }
}

private fun dimmedPods(context: Context, iconRes: Int, side: Dp): Bitmap {
    val px = (side.value * context.resources.displayMetrics.density).toInt().coerceIn(1, 512)
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    ContextCompat.getDrawable(context, iconRes)?.mutate()?.apply {
        alpha = 115
        setBounds(0, 0, px, px)
        draw(Canvas(bitmap))
    }
    return bitmap
}

private fun tileText(color: Int) = TextStyle(
    color = tileColor(color),
    fontSize = 13.sp,
    textAlign = TextAlign.Center,
)

private fun tileColor(argb: Int): ColorProvider = ColorProvider(Color(argb))
