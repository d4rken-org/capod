package eu.darken.capod.monitor.core.companion

import android.companion.CompanionDeviceManager
import android.content.IntentSender
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class ConsentFailureForwarderTest : BaseTest() {

    private val reported = mutableListOf<Pair<Boolean, String?>>()

    private val forwarder = ConsentFailureForwarder(object : CompanionDeviceGateway.Callback {
        override fun onPending(intentSender: IntentSender) = Unit
        override fun onCreated(associationId: Int) = Unit
        override fun onFailure(cancelled: Boolean, reason: String?) {
            reported += cancelled to reason
        }
    })

    @Test
    fun `legacy rejection is a cancellation`() {
        forwarder.onFailure("user_rejected")
        reported shouldBe listOf(true to "user_rejected")
    }

    @Test
    fun `legacy cancellation is a cancellation`() {
        forwarder.onFailure("canceled")
        reported shouldBe listOf(true to "canceled")
    }

    @Test
    fun `legacy timeout is a failure`() {
        forwarder.onFailure("discovery_timeout")
        reported shouldBe listOf(false to "discovery_timeout")
    }

    @Test
    fun `structured rejection without reason is a cancellation`() {
        forwarder.onFailure(CompanionDeviceManager.RESULT_USER_REJECTED, null)
        reported shouldBe listOf(true to null)
    }

    @Test
    fun `structured then legacy rejection is reported once`() {
        forwarder.onFailure(CompanionDeviceManager.RESULT_USER_REJECTED, "user_rejected")
        forwarder.onFailure("user_rejected")
        reported shouldBe listOf(true to "user_rejected")
    }

    @Test
    fun `structured then legacy failure is reported once`() {
        forwarder.onFailure(CompanionDeviceManager.RESULT_DISCOVERY_TIMEOUT, "discovery_timeout")
        forwarder.onFailure("discovery_timeout")
        reported shouldBe listOf(false to "discovery_timeout")
    }

}
