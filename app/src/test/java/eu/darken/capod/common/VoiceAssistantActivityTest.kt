package eu.darken.capod.common

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.WindowManager
import eu.darken.capod.R
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], application = Application::class)
class VoiceAssistantActivityTest {

    private val application: Application get() = RuntimeEnvironment.getApplication()

    class TestActivity : VoiceAssistantActivity() {
        var assistResult = true
        var assistCalls = 0
        val started = mutableListOf<Intent>()
        var failure: RuntimeException? = null

        override fun showAssist(args: Bundle?): Boolean {
            assistCalls++
            return assistResult
        }

        override fun startActivity(intent: Intent) {
            started.add(intent)
            failure?.let { throw it }
        }
    }

    private fun create(configure: TestActivity.() -> Unit = {}): ActivityController<TestActivity> =
        Robolectric.buildActivity(TestActivity::class.java)
            .also { it.get().configure() }
            .create().start().resume().visible()

    private fun idleFor(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun `focus asks for the assistant once and finishes`() {
        val controller = create()
        val activity = controller.get()

        controller.windowFocusChanged(true)

        activity.assistCalls shouldBe 1
        activity.started.size shouldBe 0
        activity.isFinishing shouldBe true
    }

    @Test
    fun `a refused assist request sends the voice command intent and finishes`() {
        val controller = create { assistResult = false }
        val activity = controller.get()

        controller.windowFocusChanged(true)

        activity.assistCalls shouldBe 1
        val intent = activity.started.single()
        intent.action shouldBe Intent.ACTION_VOICE_COMMAND
        (intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) shouldBe Intent.FLAG_ACTIVITY_NEW_TASK
        activity.isFinishing shouldBe true
    }

    @Test
    fun `a missing voice assistant on the fallback shows a toast`() {
        val controller = create {
            assistResult = false
            failure = ActivityNotFoundException("none")
        }

        controller.windowFocusChanged(true)
        shadowOf(Looper.getMainLooper()).idle()

        controller.get().started.size shouldBe 1
        ShadowToast.getTextOfLatestToast() shouldBe application.getString(R.string.press_action_voice_assistant_unavailable)
    }

    @Test
    fun `no focus within the timeout sends the fallback without asking for the assistant`() {
        val controller = create()
        val activity = controller.get()

        idleFor(VoiceAssistantActivity.FOCUS_TIMEOUT_MS - 100)
        activity.started.size shouldBe 0
        activity.isFinishing shouldBe false

        idleFor(200)

        activity.assistCalls shouldBe 0
        activity.started.single().action shouldBe Intent.ACTION_VOICE_COMMAND
        activity.isFinishing shouldBe true
    }

    @Test
    fun `pause before focus does not fall back by itself`() {
        val controller = create()
        val activity = controller.get()

        controller.pause()

        activity.started.size shouldBe 0
        activity.isFinishing shouldBe false

        idleFor(VoiceAssistantActivity.FOCUS_TIMEOUT_MS + 100)

        activity.assistCalls shouldBe 0
        activity.started.single().action shouldBe Intent.ACTION_VOICE_COMMAND
        activity.isFinishing shouldBe true
    }

    @Test
    fun `a second request delivered around a pause still asks for the assistant once`() {
        val controller = create()
        val activity = controller.get()

        controller.pause()
        controller.newIntent(Intent(application, VoiceAssistantActivity::class.java))
        controller.resume()
        controller.windowFocusChanged(true)

        activity.assistCalls shouldBe 1
        activity.started.size shouldBe 0
        activity.isFinishing shouldBe true
    }

    @Test
    fun `focus after a stop and restart asks for the assistant once`() {
        val controller = create()
        val activity = controller.get()

        controller.pause().stop()
        controller.restart().resume()
        controller.windowFocusChanged(true)

        activity.assistCalls shouldBe 1
        activity.started.size shouldBe 0
        activity.isFinishing shouldBe true
    }

    @Test
    fun `no focus within the timeout after a stop sends the fallback once`() {
        val controller = create()
        val activity = controller.get()

        controller.pause().stop()
        idleFor(VoiceAssistantActivity.FOCUS_TIMEOUT_MS + 100)

        activity.assistCalls shouldBe 0
        activity.started.single().action shouldBe Intent.ACTION_VOICE_COMMAND
        activity.isFinishing shouldBe true

        controller.windowFocusChanged(true)

        activity.assistCalls shouldBe 0
        activity.started.size shouldBe 1
    }

    @Test
    fun `repeated stops before focus do not fall back by themselves`() {
        val controller = create()
        val activity = controller.get()

        controller.pause().stop()
        controller.restart().resume()
        controller.pause().stop()

        activity.started.size shouldBe 0
        activity.isFinishing shouldBe false
    }

    @Test
    fun `callbacks after the request start nothing more`() {
        val controller = create { assistResult = false }
        val activity = controller.get()

        controller.windowFocusChanged(true)
        controller.windowFocusChanged(false)
        controller.windowFocusChanged(true)
        idleFor(VoiceAssistantActivity.FOCUS_TIMEOUT_MS * 2)
        controller.pause().stop()

        activity.assistCalls shouldBe 1
        activity.started.size shouldBe 1
    }

    @Test
    fun `a second request while the activity is up is ignored`() {
        val controller = create()
        val activity = controller.get()

        controller.newIntent(Intent(application, VoiceAssistantActivity::class.java))
        controller.windowFocusChanged(true)
        controller.newIntent(Intent(application, VoiceAssistantActivity::class.java))

        activity.assistCalls shouldBe 1
        activity.started.size shouldBe 0
    }

    @Test
    fun `a recreated activity finishes without a new request`() {
        val controller = Robolectric.buildActivity(TestActivity::class.java)
            .create(Bundle()).start().resume().visible()
        val activity = controller.get()

        controller.windowFocusChanged(true)
        idleFor(VoiceAssistantActivity.FOCUS_TIMEOUT_MS * 2)

        activity.assistCalls shouldBe 0
        activity.started.size shouldBe 0
        activity.isFinishing shouldBe true
    }

    @Test
    fun `the request shows over the lock screen and turns the screen on`() {
        val shadow = shadowOf(create().get())

        shadow.showWhenLocked shouldBe true
        shadow.turnScreenOn shouldBe true
    }

    @Test
    @Config(sdk = [26])
    fun `the request sets the lock screen window flags on Android 8`() {
        val flags = create().get().window.attributes.flags
        @Suppress("DEPRECATION")
        val wake = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

        (flags and wake) shouldBe wake
    }
}
