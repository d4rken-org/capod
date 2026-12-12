package eu.darken.capod.reaction.core.autoconnect

import eu.darken.capod.common.bluetooth.NudgeAttemptResult
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import java.time.Duration

class AutoConnectLogicTest : BaseTest() {

    private lateinit var autoConnect: AutoConnect

    @BeforeEach
    fun setup() {
        autoConnect = AutoConnect(
            bluetoothManager = mockk(relaxed = true),
            deviceMonitor = mockk(relaxed = true),
            nudgeCapabilityStore = mockk(relaxed = true),
            timeSource = TestTimeSource(),
        )
    }

    private fun evaluate(
        mainDeviceAddr: String? = "AA:BB:CC:DD:EE:FF",
        hasBondedDevice: Boolean = true,
        isAlreadyConnected: Boolean = false,
        condition: AutoConnectCondition = AutoConnectCondition.WHEN_SEEN,
        lidState: DualApplePods.LidState? = null,
        isBeingWorn: Boolean = false,
        isEitherPodInEar: Boolean = false,
        onePodMode: Boolean = false,
        supportsEarDetection: Boolean = false,
        hasBleSighting: Boolean = true,
    ) = autoConnect.evaluateAutoConnect(
        mainDeviceAddr = mainDeviceAddr,
        hasBondedDevice = hasBondedDevice,
        isAlreadyConnected = isAlreadyConnected,
        condition = condition,
        lidState = lidState,
        isBeingWorn = isBeingWorn,
        isEitherPodInEar = isEitherPodInEar,
        onePodMode = onePodMode,
        supportsEarDetection = supportsEarDetection,
        hasBleSighting = hasBleSighting,
    )

    @Nested
    inner class Preconditions {

        @Test
        fun `null main device address - should NOT connect`() {
            evaluate(mainDeviceAddr = null).shouldConnect shouldBe false
        }

        @Test
        fun `empty main device address - should NOT connect`() {
            evaluate(mainDeviceAddr = "").shouldConnect shouldBe false
        }

        @Test
        fun `no bonded device - should NOT connect`() {
            evaluate(hasBondedDevice = false).shouldConnect shouldBe false
        }

        @Test
        fun `already connected - should NOT connect`() {
            evaluate(isAlreadyConnected = true).shouldConnect shouldBe false
        }
    }

    @Nested
    inner class WhenSeenCondition {

        @Test
        fun `WHEN_SEEN and not connected - should connect`() {
            evaluate(condition = AutoConnectCondition.WHEN_SEEN).shouldConnect shouldBe true
        }

        @Test
        fun `WHEN_SEEN without BLE sighting - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.WHEN_SEEN,
                hasBleSighting = false,
            ).shouldConnect shouldBe false
        }
    }

    @Nested
    inner class CaseOpenCondition {

        @Test
        fun `CASE_OPEN with lid OPEN - should connect`() {
            evaluate(
                condition = AutoConnectCondition.CASE_OPEN,
                lidState = DualApplePods.LidState.OPEN,
            ).shouldConnect shouldBe true
        }

        @Test
        fun `CASE_OPEN with lid CLOSED - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.CASE_OPEN,
                lidState = DualApplePods.LidState.CLOSED,
            ).shouldConnect shouldBe false
        }

        @Test
        fun `CASE_OPEN with lid UNKNOWN - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.CASE_OPEN,
                lidState = DualApplePods.LidState.UNKNOWN,
            ).shouldConnect shouldBe false
        }

        @Test
        fun `CASE_OPEN with lid NOT_IN_CASE - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.CASE_OPEN,
                lidState = DualApplePods.LidState.NOT_IN_CASE,
            ).shouldConnect shouldBe false
        }

        @Test
        fun `CASE_OPEN with null lidState (unsupported device) - should connect (permissive fallback)`() {
            evaluate(
                condition = AutoConnectCondition.CASE_OPEN,
                lidState = null,
            ).shouldConnect shouldBe true
        }
    }

    @Nested
    inner class InEarCondition {

        @Test
        fun `IN_EAR with both pods in ear (normal mode) - should connect`() {
            evaluate(
                condition = AutoConnectCondition.IN_EAR,
                isBeingWorn = true,
                isEitherPodInEar = true,
                onePodMode = false,
                supportsEarDetection = true,
            ).shouldConnect shouldBe true
        }

        @Test
        fun `IN_EAR with no pods in ear - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.IN_EAR,
                isBeingWorn = false,
                isEitherPodInEar = false,
                onePodMode = false,
                supportsEarDetection = true,
            ).shouldConnect shouldBe false
        }

        @Test
        fun `IN_EAR with one pod in ear (normal mode, not both) - should NOT connect`() {
            evaluate(
                condition = AutoConnectCondition.IN_EAR,
                isBeingWorn = false,
                isEitherPodInEar = true,
                onePodMode = false,
                supportsEarDetection = true,
            ).shouldConnect shouldBe false
        }

        @Test
        fun `IN_EAR with one pod in ear (one-pod mode) - should connect`() {
            evaluate(
                condition = AutoConnectCondition.IN_EAR,
                isBeingWorn = false,
                isEitherPodInEar = true,
                onePodMode = true,
                supportsEarDetection = true,
            ).shouldConnect shouldBe true
        }

        @Test
        fun `IN_EAR with unsupported device - should connect (permissive fallback)`() {
            evaluate(
                condition = AutoConnectCondition.IN_EAR,
                isBeingWorn = false,
                isEitherPodInEar = false,
                supportsEarDetection = false,
            ).shouldConnect shouldBe true
        }
    }

    @Nested
    inner class Backoff {

        private val timeSource = TestTimeSource()
        private val backoff = AutoConnect.NudgeBackoff(timeSource)

        @Test
        fun `first attempt is allowed`() {
            backoff.mayAttempt(ADDRESS) shouldBe true
        }

        @Test
        fun `rejected attempt blocks retries until the rejected backoff passes`() {
            backoff.mayAttempt(ADDRESS) shouldBe true
            backoff.onAttempt(ADDRESS, NudgeAttemptResult.Rejected)

            timeSource.advanceBy(Duration.ofSeconds(59))
            backoff.mayAttempt(ADDRESS) shouldBe false

            timeSource.advanceBy(Duration.ofSeconds(1))
            backoff.mayAttempt(ADDRESS) shouldBe true
        }

        @Test
        fun `accepted attempt blocks retries for the shorter accepted backoff`() {
            backoff.mayAttempt(ADDRESS) shouldBe true
            backoff.onAttempt(ADDRESS, NudgeAttemptResult.Accepted)

            timeSource.advanceBy(Duration.ofSeconds(14))
            backoff.mayAttempt(ADDRESS) shouldBe false

            timeSource.advanceBy(Duration.ofSeconds(1))
            backoff.mayAttempt(ADDRESS) shouldBe true
        }

        @Test
        fun `condition becoming met again allows an immediate attempt`() {
            backoff.mayAttempt(ADDRESS) shouldBe true
            backoff.onAttempt(ADDRESS, NudgeAttemptResult.Rejected)
            backoff.mayAttempt(ADDRESS) shouldBe false

            backoff.onConditionUnmet()
            backoff.mayAttempt(ADDRESS) shouldBe true
        }

        @Test
        fun `backoff is per address`() {
            backoff.mayAttempt(ADDRESS) shouldBe true
            backoff.onAttempt(ADDRESS, NudgeAttemptResult.Rejected)

            backoff.mayAttempt(OTHER_ADDRESS) shouldBe true
        }
    }

    @Nested
    inner class Hold {

        private val timeSource = TestTimeSource()
        private val hold = AutoConnect.ReconnectHold(timeSource)

        @Test
        fun `holds after the address was connected and then lost`() {
            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true
            hold.isHeld(ADDRESS) shouldBe true
        }

        @Test
        fun `no hold on first sight without a prior connection`() {
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `reset ends the hold`() {
            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true

            hold.reset()
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `reset before the disconnect drops the connection mark`() {
            hold.onConnected(ADDRESS)
            hold.reset()

            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `reconnecting arms a new hold for the next disconnect`() {
            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true
            hold.reset()

            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true
        }

        @Test
        fun `losing the sighting while held ends the hold`() {
            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true

            hold.onNotSeen(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `disconnect before the first sighting holds when sighted within the grace`() {
            hold.onConnected(ADDRESS)
            hold.onNotSeen(ADDRESS)

            timeSource.advanceBy(Duration.ofSeconds(29))
            hold.isHeld(ADDRESS) shouldBe true
        }

        @Test
        fun `disconnect before the first sighting does not hold when sighted after the grace`() {
            hold.onConnected(ADDRESS)
            hold.onNotSeen(ADDRESS)

            timeSource.advanceBy(Duration.ofSeconds(31))
            hold.isHeld(ADDRESS) shouldBe false
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `grace counts from the first unseen observation`() {
            hold.onConnected(ADDRESS)
            hold.onNotSeen(ADDRESS)
            timeSource.advanceBy(Duration.ofSeconds(20))
            hold.onNotSeen(ADDRESS)

            timeSource.advanceBy(Duration.ofSeconds(11))
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `not seen reports a recent loss only within the grace`() {
            hold.onConnected(ADDRESS)
            hold.onNotSeen(ADDRESS) shouldBe true

            timeSource.advanceBy(Duration.ofSeconds(29))
            hold.onNotSeen(ADDRESS) shouldBe true

            timeSource.advanceBy(Duration.ofSeconds(2))
            hold.onNotSeen(ADDRESS) shouldBe false
        }

        @Test
        fun `not seen without a prior connection reports no recent loss`() {
            hold.onNotSeen(ADDRESS) shouldBe false
        }

        @Test
        fun `not seen while held reports no recent loss`() {
            hold.onConnected(ADDRESS)
            hold.isHeld(ADDRESS) shouldBe true

            hold.onNotSeen(ADDRESS) shouldBe false
        }

        @Test
        fun `condition unmet during the grace resets`() {
            hold.onConnected(ADDRESS)
            hold.onNotSeen(ADDRESS)
            timeSource.advanceBy(Duration.ofSeconds(10))

            hold.reset()
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `switching the address drops the previous state`() {
            hold.onConnected(ADDRESS)

            hold.isHeld(OTHER_ADDRESS) shouldBe false
            hold.isHeld(ADDRESS) shouldBe false
        }

        @Test
        fun `connection of another address replaces the tracked one`() {
            hold.onConnected(ADDRESS)
            hold.onConnected(OTHER_ADDRESS)

            hold.isHeld(OTHER_ADDRESS) shouldBe true
            hold.isHeld(ADDRESS) shouldBe false
        }
    }

    companion object {
        private const val ADDRESS = "AA:BB:CC:DD:EE:FF"
        private const val OTHER_ADDRESS = "AA:BB:CC:DD:EE:F0"
    }
}
