package eu.darken.capod.monitor.ui

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import eu.darken.capod.R
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

// Multiple API levels, because RemoteViews restricts which view classes it can inflate.
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [26, 34], application = Application::class)
class MonitorNotificationViewFactoryTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun earbuds(hasCase: Boolean): PodDevice = mockk(relaxed = true) {
        every { hasDualPods } returns true
        every { this@mockk.hasCase } returns hasCase
        every { model } returns PodModel.AIRPODS_PRO
        every { leftPodIcon } returns R.drawable.device_airpods_gen1_left
        every { rightPodIcon } returns R.drawable.device_airpods_gen1_right
        every { caseIcon } returns R.drawable.device_airpods_gen1_case
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private fun renderBig(
        device: PodDevice,
        labels: Map<Int, String>,
        configure: (View) -> Unit = {},
    ): View {
        val view = MonitorNotificationViewFactory(context)
            .createBigContentView(device)
            .apply(context, FrameLayout(context))
        labels.forEach { (id, text) -> view.findViewById<TextView>(id).text = text }
        configure(view)
        val width = dp(360)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        return view
    }

    @Test
    fun `expanded battery bars share one width regardless of label length`() {
        val view = renderBig(
            earbuds(hasCase = true),
            mapOf(
                R.id.pod_left_label to "95%",
                R.id.pod_case_label to "88% · 0.8 charges",
                R.id.pod_right_label to "92% · 5h 25m",
            ),
        )

        val widths = listOf(R.id.pod_left_progress, R.id.pod_case_progress, R.id.pod_right_progress)
            .map { view.findViewById<View>(it).width }

        widths.distinct() shouldHaveSize 1
        widths.first() shouldBeGreaterThan 0
    }

    @Test
    fun `hidden case row takes no space`() {
        val labels = mapOf(
            R.id.pod_left_label to "95%",
            R.id.pod_right_label to "92% · 5h 25m",
        )
        val withCase = renderBig(earbuds(hasCase = true), labels)
        val withoutCase = renderBig(earbuds(hasCase = false), labels)

        listOf(R.id.pod_case_icon, R.id.pod_case_progress, R.id.pod_case_label, R.id.pod_case_status).forEach {
            withoutCase.findViewById<View>(it).visibility shouldBe View.GONE
        }
        withoutCase.findViewById<View>(R.id.pod_right_icon).top shouldBe
            withCase.findViewById<View>(R.id.pod_case_icon).top
        val left = withoutCase.findViewById<View>(R.id.pod_left_progress)
        withoutCase.findViewById<View>(R.id.pod_right_progress).width shouldBe left.width
        left.width shouldBeGreaterThan 0
    }

    private fun View.assertRowSpacing() {
        val leftIcon = findViewById<View>(R.id.pod_left_icon)
        val leftLabel = findViewById<View>(R.id.pod_left_label)
        val caseIcon = findViewById<View>(R.id.pod_case_icon)
        val caseLabel = findViewById<View>(R.id.pod_case_label)

        minOf(leftIcon.top, leftLabel.top) shouldBe dp(4)
        val gap = minOf(caseIcon.top, caseLabel.top) - maxOf(leftIcon.bottom, leftLabel.bottom)
        gap shouldBeGreaterThanOrEqual dp(8)
    }

    @Test
    fun `rows keep their vertical spacing`() {
        renderBig(earbuds(hasCase = true), emptyMap()).assertRowSpacing()
    }

    @Test
    fun `rows keep their vertical spacing when a label is taller than the icon`() {
        renderBig(earbuds(hasCase = true), emptyMap()) {
            it.findViewById<TextView>(R.id.pod_left_label).minHeight = dp(40)
        }.assertRowSpacing()
    }

    @Test
    fun `a long label cannot squeeze the bars away`() {
        val cap = dp(144)
        val view = renderBig(
            earbuds(hasCase = true),
            mapOf(R.id.pod_left_label to "95% · " + "x".repeat(cap * 2)),
        )

        val label = view.findViewById<View>(R.id.pod_left_label)
        label.width shouldBeLessThanOrEqual cap
        label.width shouldBeGreaterThan 0
        val widths = listOf(R.id.pod_left_progress, R.id.pod_case_progress, R.id.pod_right_progress)
            .map { view.findViewById<View>(it).width }
        widths.distinct() shouldHaveSize 1
        widths.first() shouldBeGreaterThan 0
    }
}
