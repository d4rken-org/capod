package eu.darken.capod.main.ui.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import testhelpers.BaseTest
import testhelpers.TestApplication
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class GlanceWidgetContentAlignmentTest : BaseTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `narrow layout lines up the pod icons in a centered block`() {
        val state = WidgetRenderState.previewDualPod(layout = BatteryLayout.NARROW).copy(
            leftPercent = 0.95f,
            leftEstimate = "5h 25m",
            leftInEar = true,
            rightPercent = 0.92f,
            rightEstimate = null,
            rightCharging = false,
            caseCharging = true,
        ).withoutDeviceLabel()

        val rendered = render(state, DpSize(200.dp, 150.dp))
        val rows = rendered.imageRows()

        rows shouldHaveSize 3
        withClue("pod icon left edges") { rows.map { it.first().left }.distinct() shouldHaveSize 1 }
        rendered.shouldBeHorizontallyCentered()
    }

    @Test
    fun `tiny layout lines up the pod icons in a centered block`() {
        val state = WidgetRenderState.previewDualPod(layout = BatteryLayout.TINY_COLUMN).copy(
            leftPercent = 0.05f,
            rightPercent = 1.0f,
            casePercent = 0.5f,
        )

        val rendered = render(state, DpSize(60.dp, 150.dp))
        val rows = rendered.imageRows()

        rows shouldHaveSize 3
        withClue("pod icon left edges") { rows.map { it.first().left }.distinct() shouldHaveSize 1 }
        rendered.shouldBeHorizontallyCentered()
    }

    @Test
    fun `wide layout keeps every pod icon in place in evenly spaced slots`() {
        val idle = WidgetRenderState.previewDualPod(layout = BatteryLayout.WIDE).copy(
            leftCharging = false,
            leftInEar = false,
            leftEstimate = null,
            rightCharging = false,
            rightInEar = false,
            rightEstimate = null,
            caseCharging = false,
        )
        val size = DpSize(340.dp, 110.dp)

        val rendered = render(idle, size)
        val idleLefts = rendered.wideIconLefts()
        val paddingPx = (ROOT_PADDING_DP * context.resources.displayMetrics.density).roundToInt()
        val third = (rendered.widthPx - 2 * paddingPx) / 3

        idleLefts shouldHaveSize 3
        withClue("slot starts $idleLefts, expected stride $third after $paddingPx padding") {
            idleLefts[0] shouldBe paddingPx
            (idleLefts[1] - idleLefts[0] - third).absoluteValue shouldBeLessThanOrEqual 1
            (idleLefts[2] - idleLefts[1] - third).absoluteValue shouldBeLessThanOrEqual 1
        }
        withClue("left pod in ear with estimate") {
            render(idle.copy(leftInEar = true, leftEstimate = "5h 25m"), size).wideIconLefts() shouldBe idleLefts
        }
        withClue("case charging") {
            render(idle.copy(caseCharging = true), size).wideIconLefts() shouldBe idleLefts
        }
        withClue("right pod charging with estimate") {
            render(idle.copy(rightCharging = true, rightEstimate = "25m"), size).wideIconLefts() shouldBe idleLefts
        }
    }

    private data class Placed(val left: Int, val top: Int, val width: Int, val isImage: Boolean)

    private class Rendered(val widthPx: Int, val views: List<Placed>)

    private fun render(state: WidgetRenderState, size: DpSize): Rendered {
        val remoteViews = runBlocking {
            GlanceRemoteViews().compose(context, size) { GlanceWidgetContent(state, context) }.remoteViews
        }
        val view = remoteViews.apply(context, FrameLayout(context))
        val density = context.resources.displayMetrics.density
        val widthPx = (size.width.value * density).roundToInt()
        val heightPx = (size.height.value * density).roundToInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widthPx, heightPx)
        val placed = mutableListOf<Placed>().also { view.collectLeaves(0, 0, it) }
        // Skips the widget-wide background image
        return Rendered(widthPx, placed.filter { it.width < widthPx })
    }

    private fun View.collectLeaves(offsetX: Int, offsetY: Int, out: MutableList<Placed>) {
        val x = offsetX + left
        val y = offsetY + top
        if (visibility == View.VISIBLE && (this is ImageView || this is TextView)) {
            out.add(Placed(x, y, width, isImage = this is ImageView))
        }
        if (this is ViewGroup) {
            for (i in 0 until childCount) getChildAt(i).collectLeaves(x, y, out)
        }
    }

    private fun WidgetRenderState.DualPod.withoutDeviceLabel() = copy(theme = theme.copy(showDeviceLabel = false))

    /** Images grouped into rows by their top edge, each row ordered left to right. */
    private fun Rendered.imageRows(): List<List<Placed>> = views
        .filter { it.isImage }
        .groupBy { it.top }
        .toSortedMap()
        .values
        .map { row -> row.sortedBy { it.left } }

    private fun Rendered.wideIconLefts(): List<Int> {
        val sizePx = (WIDE_ICON_DP * context.resources.displayMetrics.density).roundToInt()
        return views.filter { it.isImage && it.width == sizePx }.map { it.left }.sorted()
    }

    private fun Rendered.shouldBeHorizontallyCentered() {
        val startGap = views.minOf { it.left }
        val endGap = widthPx - views.maxOf { it.left + it.width }
        withClue("gap before block $startGap, after block $endGap") {
            (startGap - endGap).absoluteValue shouldBeLessThanOrEqual 2
        }
    }

    companion object {
        private const val WIDE_ICON_DP = 40
        private const val ROOT_PADDING_DP = 16
    }
}
