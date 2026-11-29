package eu.darken.capod.main.ui.widget

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import testhelpers.BaseTest
import testhelpers.TestApplication

/**
 * On Android 12+ the widget host reapplies an update onto the views it already shows, so every
 * state has to write each cell's background, or the previous highlight stays on screen.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class GlanceAncWidgetContentReapplyTest : BaseTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `quad corners clears the previous highlight`() = verifyTransitions(AncLayout.QUAD_CORNERS, DpSize(60.dp, 60.dp))

    @Test
    fun `row icons clears the previous highlight`() = verifyTransitions(AncLayout.ROW_ICONS, DpSize(250.dp, 60.dp))

    @Test
    fun `column icons clears the previous highlight`() = verifyTransitions(AncLayout.COLUMN_ICONS, DpSize(60.dp, 250.dp))

    @Test
    fun `grid clears the previous highlight`() = verifyTransitions(AncLayout.GRID_2X2, DpSize(150.dp, 150.dp))

    @Test
    fun `row clears the previous highlight`() = verifyTransitions(AncLayout.ROW, DpSize(300.dp, 100.dp))

    @Test
    fun `column clears the previous highlight`() = verifyTransitions(AncLayout.COLUMN, DpSize(120.dp, 250.dp))

    private fun verifyTransitions(layout: AncLayout, size: DpSize) = assertSoftly {
        verifyReapply(
            layout = layout,
            size = size,
            from = active(layout, AncMode.Value.ON),
            to = active(layout, AncMode.Value.TRANSPARENCY),
            expectedActive = AncMode.Value.TRANSPARENCY,
            expectedPending = null,
        )
        verifyReapply(
            layout = layout,
            size = size,
            from = active(layout, AncMode.Value.ON),
            to = pending(layout, AncMode.Value.TRANSPARENCY),
            expectedActive = null,
            expectedPending = AncMode.Value.TRANSPARENCY,
        )
        verifyReapply(
            layout = layout,
            size = size,
            from = pending(layout, AncMode.Value.TRANSPARENCY),
            to = active(layout, AncMode.Value.ON),
            expectedActive = AncMode.Value.ON,
            expectedPending = null,
        )
    }

    private fun verifyReapply(
        layout: AncLayout,
        size: DpSize,
        from: AncWidgetRenderState.Active,
        to: AncWidgetRenderState.Active,
        expectedActive: AncMode.Value?,
        expectedPending: AncMode.Value?,
    ) {
        val parent = FrameLayout(context)
        val view = render(from, size).apply(context, parent)
        render(to, size).reapply(context, view)
        val fresh = render(to, size).apply(context, parent)

        val transition = "$layout ${from.describe()} -> ${to.describe()}"
        val labelOf = { mode: AncMode.Value? -> listOfNotNull(to.modes.firstOrNull { it.mode == mode }?.label) }
        val ownerChecked = layout != AncLayout.ROW && layout != AncLayout.COLUMN

        withClue("$transition: active highlights after reapply") {
            view.highlightOwners(ACTIVE_COLOR).size shouldBe labelOf(expectedActive).size
        }
        withClue("$transition: pending highlights after reapply") {
            view.highlightOwners(PENDING_COLOR).size shouldBe labelOf(expectedPending).size
        }
        withClue("$transition: active highlights, reapply vs fresh apply") {
            view.highlightOwners(ACTIVE_COLOR).size shouldBe fresh.highlightOwners(ACTIVE_COLOR).size
        }
        withClue("$transition: pending highlights, reapply vs fresh apply") {
            view.highlightOwners(PENDING_COLOR).size shouldBe fresh.highlightOwners(PENDING_COLOR).size
        }
        if (ownerChecked) {
            withClue("$transition: active highlight owner") {
                view.highlightOwners(ACTIVE_COLOR) shouldBe labelOf(expectedActive)
            }
            withClue("$transition: pending highlight owner") {
                view.highlightOwners(PENDING_COLOR) shouldBe labelOf(expectedPending)
            }
        }
    }

    private fun render(state: AncWidgetRenderState, size: DpSize) = runBlocking {
        GlanceRemoteViews().compose(context, size) { GlanceAncWidgetContent(state, context, 1) }.remoteViews
    }

    private fun active(layout: AncLayout, mode: AncMode.Value) = AncWidgetRenderState.previewActive(
        context,
        layout = layout,
        activeMode = mode,
        activeColor = ACTIVE_COLOR,
    )

    private fun pending(layout: AncLayout, mode: AncMode.Value) = active(layout, mode).let { state ->
        state.copy(
            modes = state.modes.map {
                it.copy(state = if (it.mode == mode) ButtonState.PENDING else ButtonState.INACTIVE)
            },
        )
    }

    private fun AncWidgetRenderState.Active.describe(): String =
        modes.filter { it.state != ButtonState.INACTIVE }.joinToString { "${it.state}(${it.mode})" }

    /** The mode label of every view whose background is [color], taken from the icon it holds. */
    private fun View.highlightOwners(color: Int): List<String?> {
        val owners = mutableListOf<String?>()
        val bg = background
        if (bg is ColorDrawable && bg.color == color) owners.add(iconLabel())
        if (this is ViewGroup) {
            for (i in 0 until childCount) owners.addAll(getChildAt(i).highlightOwners(color))
        }
        return owners
    }

    private fun View.iconLabel(): String? {
        if (this is ImageView && contentDescription != null) return contentDescription.toString()
        if (this is ViewGroup) {
            for (i in 0 until childCount) getChildAt(i).iconLabel()?.let { return it }
        }
        return null
    }

    companion object {
        private val ACTIVE_COLOR = 0xFF3366CC.toInt()
        private val PENDING_COLOR = Color.argb(
            153,
            Color.red(ACTIVE_COLOR),
            Color.green(ACTIVE_COLOR),
            Color.blue(ACTIVE_COLOR),
        )
    }
}
