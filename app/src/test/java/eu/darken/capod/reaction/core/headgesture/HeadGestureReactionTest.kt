package eu.darken.capod.reaction.core.headgesture

import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.telephony.CallControl
import eu.darken.capod.common.telephony.CallStateMonitor
import eu.darken.capod.common.telephony.CallStateMonitor.CallState
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapMotionSample
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddyMotion
import eu.darken.capod.profiles.core.ReactionConfig
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.TestTimeSource

class HeadGestureReactionTest : BaseTest() {

    private val address: BluetoothAddress = "AA:BB:CC:DD:EE:FF"
    private val sessionId = 7L
    private val motionId = 16

    private lateinit var callStates: MutableSharedFlow<CallState>
    private lateinit var samples: MutableSharedFlow<AapMotionSample>
    private lateinit var devicesFlow: MutableStateFlow<List<PodDevice>>
    private lateinit var missingPermissions: MutableStateFlow<Set<Permission>>
    private lateinit var upgradeInfo: MutableStateFlow<UpgradeRepo.Info>
    private lateinit var callStateMonitor: CallStateMonitor
    private lateinit var callControl: CallControl
    private lateinit var aapManager: AapConnectionManager
    private lateinit var deviceMonitor: DeviceMonitor
    private lateinit var upgradeRepo: UpgradeRepo
    private lateinit var permissionTool: PermissionTool
    private lateinit var timeSource: TestTimeSource

    private lateinit var allStates: MutableStateFlow<Map<BluetoothAddress, AapPodState>>
    private var loneRing = true
    private var platformCallState: CallState? = CallState.RINGING
    private var phonePermission = true
    private val sent = mutableListOf<Pair<Long, AapCommand.MotionStream>>()
    private var nextSequence = 0

    private fun aapState(
        inEar: Boolean = true,
        connection: AapPodState.ConnectionState = AapPodState.ConnectionState.READY,
        motionServiceId: Int? = motionId,
    ): AapPodState {
        val placement = if (inEar) AapSetting.EarDetection.PodPlacement.IN_EAR else AapSetting.EarDetection.PodPlacement.NOT_IN_EAR
        return AapPodState(connectionState = connection, motionServiceId = motionServiceId)
            .withSetting(AapSetting.EarDetection::class, AapSetting.EarDetection(placement, placement))
    }

    private fun device(
        headGestures: Boolean = true,
        model: PodModel = PodModel.AIRPODS_PRO2_USBC,
        aap: AapPodState? = aapState(),
        deviceAddress: BluetoothAddress = address,
    ): PodDevice = mockk(relaxed = true) {
        every { profileId } returns "profile-$deviceAddress"
        every { this@mockk.address } returns deviceAddress
        every { this@mockk.model } returns model
        every { reactions } returns ReactionConfig(headGestures = headGestures)
        every { this@mockk.aap } returns aap
    }

    /** Sets the device list and the manager's session state together. */
    private fun setAap(aap: AapPodState?, session: Long = sessionId, headGestures: Boolean = true) {
        devicesFlow.value = listOf(device(aap = aap, headGestures = headGestures))
        allStates.value = aap?.let { mapOf(address to it.copy(sessionId = session)) } ?: emptyMap()
    }

    private fun info(pro: Boolean, settled: Boolean = true): UpgradeRepo.Info = mockk {
        every { isPro } returns pro
        every { isSettled } returns settled
        every { error } returns null
    }

    @BeforeEach
    fun setup() {
        sent.clear()
        nextSequence = 0
        loneRing = true
        platformCallState = CallState.RINGING
        phonePermission = true
        callStates = MutableSharedFlow(extraBufferCapacity = 16)
        samples = MutableSharedFlow(extraBufferCapacity = 512)
        devicesFlow = MutableStateFlow(emptyList())
        allStates = MutableStateFlow(emptyMap())
        missingPermissions = MutableStateFlow(emptySet())
        upgradeInfo = MutableStateFlow(info(pro = true))
        callStateMonitor = mockk {
            every { isSupported } returns true
            every { hasPermission } answers { phonePermission }
            every { isLoneRing() } answers { loneRing }
            every { currentCallState() } answers { platformCallState }
            every { callStates() } returns callStates
        }
        callControl = mockk {
            every { hasPermission } returns true
            every { acceptRingingCall() } returns true
            every { endRingingCall() } returns true
        }
        aapManager = mockk {
            every { this@mockk.allStates } returns this@HeadGestureReactionTest.allStates
            every { motionSamples } returns samples
            coEvery { sendCommand(address, any(), any()) } answers {
                sent += thirdArg<Long?>()!! to secondArg<AapCommand>() as AapCommand.MotionStream
            }
        }
        deviceMonitor = mockk { every { devices } returns devicesFlow }
        upgradeRepo = mockk {
            every { this@mockk.upgradeInfo } returns this@HeadGestureReactionTest.upgradeInfo
            coEvery { refresh() } returns Unit
        }
        permissionTool = mockk { every { this@mockk.missingPermissions } returns this@HeadGestureReactionTest.missingPermissions }
        timeSource = TestTimeSource()
        setAap(aapState())
    }

    private fun TestScope.launchReaction() = HeadGestureReaction(
        callStateMonitor = callStateMonitor,
        callControl = callControl,
        aapManager = aapManager,
        deviceMonitor = deviceMonitor,
        upgradeRepo = upgradeRepo,
        permissionTool = permissionTool,
        timeSource = timeSource,
    ).monitor().launchIn(this).also { runCurrent() }

    private suspend fun TestScope.call(state: CallState) {
        callStates.emit(state)
        runCurrent()
    }

    private suspend fun TestScope.ring() {
        call(CallState.IDLE)
        call(CallState.RINGING)
    }

    private suspend fun TestScope.replay(
        fixture: List<HeadGestureFixtures.Sample>,
        sampleSession: Long = sessionId,
        sequenceStep: Int = 1,
    ) {
        fixture.forEach { s ->
            nextSequence += sequenceStep
            val sample = RtBuddyMotion.Frame.Sample(nextSequence, 0, 0, 0, 0, s.horizontal, s.vertical)
            samples.emit(AapMotionSample(address, sampleSession, sample, receivedAtMs = 10_000 + s.timeMs))
            runCurrent()
        }
    }

    private fun starts(session: Long = sessionId) = sent.count { it.first == session && it.second.start }
    private fun stops(session: Long = sessionId) = sent.count { it.first == session && !it.second.start }

    @Test
    fun `nod while ringing answers and stops the stream`() = runTest {
        val job = launchReaction()
        ring()
        sent.single().second shouldBe AapCommand.MotionStream(motionId, sent.single().second.sequence, start = true)

        replay(HeadGestureFixtures.NODS)

        verify(exactly = 1) { callControl.acceptRingingCall() }
        verify(exactly = 0) { callControl.endRingingCall() }
        starts() shouldBe 1
        stops() shouldBe 1
        job.cancel()
    }

    @Test
    fun `shake while ringing declines`() = runTest {
        val job = launchReaction()
        ring()
        replay(HeadGestureFixtures.SHAKES)

        verify(exactly = 1) { callControl.endRingingCall() }
        verify(exactly = 0) { callControl.acceptRingingCall() }
        stops() shouldBe 1
        job.cancel()
    }

    @Test
    fun `one action per ring`() = runTest {
        val job = launchReaction()
        ring()
        replay(HeadGestureFixtures.NODS)
        replay(HeadGestureFixtures.SHAKES)

        verify(exactly = 1) { callControl.acceptRingingCall() }
        verify(exactly = 0) { callControl.endRingingCall() }
        job.cancel()
    }

    @Test
    fun `answering by hand stops the stream and ignores later movement`() = runTest {
        val job = launchReaction()
        ring()
        call(CallState.OFFHOOK)
        stops() shouldBe 1
        replay(HeadGestureFixtures.SHAKES)

        verify(exactly = 0) { callControl.endRingingCall() }
        job.cancel()
    }

    @Test
    fun `a gesture is dropped when the call stopped being a lone ring before acting`() = runTest {
        val job = launchReaction()
        ring()
        // Another call came up; its state callback hasn't arrived yet.
        loneRing = false
        replay(HeadGestureFixtures.SHAKES)

        verify(exactly = 0) { callControl.endRingingCall() }
        stops() shouldBe 1
        job.cancel()
    }

    @Test
    fun `call waiting never arms`() = runTest {
        val job = launchReaction()
        call(CallState.IDLE)
        call(CallState.OFFHOOK)
        call(CallState.RINGING)
        replay(HeadGestureFixtures.SHAKES)

        starts() shouldBe 0
        verify(exactly = 0) { callControl.endRingingCall() }
        job.cancel()
    }

    @Test
    fun `a ring while another call is active elsewhere never arms`() = runTest {
        loneRing = false
        val job = launchReaction()
        ring()
        advanceTimeBy(2_000)
        runCurrent()

        sent shouldBe emptyList()
        job.cancel()
    }

    @Test
    fun `a ring while a call is up on the other SIM never arms`() = runTest {
        platformCallState = CallState.OFFHOOK
        val job = launchReaction()
        ring()
        advanceTimeBy(2_000)
        runCurrent()

        sent shouldBe emptyList()
        job.cancel()
    }

    @Test
    fun `the ringtone audio mode arriving shortly after RINGING still arms`() = runTest {
        loneRing = false
        val job = launchReaction()
        ring()
        advanceTimeBy(500)
        loneRing = true
        advanceTimeBy(200)
        runCurrent()

        starts() shouldBe 1
        job.cancel()
    }

    @Test
    fun `a gesture is dropped when the platform no longer reports ringing`() = runTest {
        val job = launchReaction()
        ring()
        // Answered on screen; the OFFHOOK callback hasn't arrived yet.
        platformCallState = CallState.OFFHOOK
        replay(HeadGestureFixtures.SHAKES)

        verify(exactly = 0) { callControl.endRingingCall() }
        job.cancel()
    }

    @Test
    fun `a ring already in progress at registration never arms`() = runTest {
        val job = launchReaction()
        call(CallState.RINGING)

        sent shouldBe emptyList()
        job.cancel()
    }

    @Test
    fun `no gesture stops after the timeout`() = runTest {
        val job = launchReaction()
        ring()
        replay(HeadGestureFixtures.STILL)
        advanceTimeBy(31_000)
        runCurrent()

        stops() shouldBe 1
        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `a second ring after the first ended arms again`() = runTest {
        val job = launchReaction()
        ring()
        call(CallState.IDLE)
        call(CallState.RINGING)

        starts() shouldBe 2
        stops() shouldBe 1
        job.cancel()
    }

    @Test
    fun `cancelling the monitor while streaming still sends STOP`() = runTest {
        val job = launchReaction()
        ring()
        starts() shouldBe 1
        job.cancel()
        runCurrent()

        stops() shouldBe 1
    }

    @Test
    fun `a START cancelled mid-write still sends STOP`() = runTest {
        coEvery { aapManager.sendCommand(address, any(), sessionId) } coAnswers {
            val command = secondArg<AapCommand>() as AapCommand.MotionStream
            sent += sessionId to command
            if (command.start) awaitCancellation()
        }
        val job = launchReaction()
        ring()
        call(CallState.IDLE)

        starts() shouldBe 1
        stops() shouldBe 1
        job.cancel()
    }

    @Test
    fun `samples from another session are ignored`() = runTest {
        val job = launchReaction()
        ring()
        replay(HeadGestureFixtures.NODS, sampleSession = sessionId + 1)

        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `STOP is not sent to a newer session at the same address`() = runTest {
        val job = launchReaction()
        ring()
        // Reconnect: same address, new session that never got a START.
        allStates.value = mapOf(address to aapState().copy(sessionId = sessionId + 1))
        call(CallState.IDLE)

        starts() shouldBe 1
        stops(sessionId) shouldBe 0
        sent.count { it.first == sessionId + 1 } shouldBe 0
        job.cancel()
    }

    @Test
    fun `STOP is not sent to a reassigned service`() = runTest {
        val job = launchReaction()
        ring()
        setAap(aapState(motionServiceId = null))
        runCurrent()

        stops() shouldBe 0
        job.cancel()
    }

    @Test
    fun `a failed START keeps the next ring working`() = runTest {
        coEvery { aapManager.sendCommand(address, any(), sessionId) } throws IllegalStateException("socket")
        val job = launchReaction()
        ring()
        call(CallState.IDLE)

        coEvery { aapManager.sendCommand(address, any(), sessionId) } answers {
            sent += sessionId to secondArg<AapCommand>() as AapCommand.MotionStream
        }
        call(CallState.RINGING)
        starts() shouldBe 1
        job.cancel()
    }

    @Test
    fun `a failed STOP keeps the next ring working`() = runTest {
        coEvery { aapManager.sendCommand(address, any(), sessionId) } coAnswers {
            val command = secondArg<AapCommand>() as AapCommand.MotionStream
            if (!command.start) throw IllegalStateException("socket")
            sent += sessionId to command
        }
        val job = launchReaction()
        ring()
        call(CallState.IDLE)
        call(CallState.RINGING)

        starts() shouldBe 2
        job.cancel()
    }

    @Test
    fun `taking the AirPods out mid-ring aborts`() = runTest {
        val job = launchReaction()
        ring()
        setAap(aapState(inEar = false))
        runCurrent()

        stops() shouldBe 1
        replay(HeadGestureFixtures.NODS)
        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `turning the toggle off mid-ring stops the stream`() = runTest {
        val job = launchReaction()
        ring()
        setAap(aapState(), headGestures = false)
        runCurrent()

        stops() shouldBe 1
        replay(HeadGestureFixtures.NODS)
        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `losing the AAP session mid-ring aborts`() = runTest {
        val job = launchReaction()
        ring()
        devicesFlow.value = listOf(device(aap = aapState(connection = AapPodState.ConnectionState.DISCONNECTED)))
        runCurrent()

        replay(HeadGestureFixtures.NODS)
        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `a primary device change mid-ring aborts`() = runTest {
        val job = launchReaction()
        ring()
        devicesFlow.value = listOf(device(deviceAddress = "11:22:33:44:55:66"), device())
        runCurrent()

        stops() shouldBe 1
        replay(HeadGestureFixtures.NODS)
        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `sequence gaps reset the detector`() = runTest {
        val job = launchReaction()
        ring()
        replay(HeadGestureFixtures.NODS, sequenceStep = 10)

        verify(exactly = 0) { callControl.acceptRingingCall() }
        job.cancel()
    }

    @Test
    fun `nothing is sent when not eligible at ring time`() = runTest {
        val cases: List<Pair<String, () -> Unit>> = listOf(
            "not worn" to { setAap(aapState(inEar = false)) },
            "no session" to { setAap(null) },
            "no motion service" to { setAap(aapState(motionServiceId = null)) },
            "not ready" to { setAap(aapState(connection = AapPodState.ConnectionState.HANDSHAKING)) },
            "no call permission" to { every { callControl.hasPermission } returns false },
        )
        cases.forEach { (name, arrange) ->
            setAap(aapState())
            every { callControl.hasPermission } returns true
            arrange()
            val job = launchReaction()
            ring()
            call(CallState.IDLE)
            job.cancel()
            withClue(name) { sent shouldBe emptyList() }
        }
    }

    @Test
    fun `nothing is sent without pro`() = runTest {
        upgradeInfo.value = info(pro = false)
        val job = launchReaction()
        ring()
        advanceTimeBy(6_000)
        runCurrent()

        sent shouldBe emptyList()
        job.cancel()
    }

    @Test
    fun `a ring arms at once while billing is still connecting`() = runTest {
        // Before Play answers, an install with recent Pro history already reads as Pro; the gesture can't wait.
        upgradeInfo.value = info(pro = true, settled = false)
        val job = launchReaction()
        ring()

        starts() shouldBe 1
        job.cancel()
    }

    @Test
    fun `a ring doesn't arm while billing is connecting without Pro history`() = runTest {
        upgradeInfo.value = info(pro = false, settled = false)
        val job = launchReaction()
        ring()

        starts() shouldBe 0
        job.cancel()
    }

    @Test
    fun `call state is not observed without permission or support`() = runTest {
        phonePermission = false
        val job = launchReaction()
        verify(exactly = 0) { callStateMonitor.callStates() }
        job.cancel()

        phonePermission = true
        every { callStateMonitor.isSupported } returns false
        val job2 = launchReaction()
        verify(exactly = 0) { callStateMonitor.callStates() }
        job2.cancel()
    }

    @Test
    fun `granting the permission starts observing without a device change`() = runTest {
        phonePermission = false
        missingPermissions.value = setOf(Permission.READ_PHONE_STATE)
        val job = launchReaction()
        verify(exactly = 0) { callStateMonitor.callStates() }

        phonePermission = true
        missingPermissions.value = emptySet()
        runCurrent()

        verify(exactly = 1) { callStateMonitor.callStates() }
        job.cancel()
    }

    @Test
    fun `a motion stream nobody owns gets stopped`() = runTest {
        val job = launchReaction()
        replay(HeadGestureFixtures.STILL.take(10))

        stops() shouldBe 1
        job.cancel()
    }

}
