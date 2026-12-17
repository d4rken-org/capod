package eu.darken.capod.pods.core.apple.aap.engine

import eu.darken.capod.common.TimeSource
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapDeviceProfile
import eu.darken.capod.pods.core.apple.aap.protocol.AapMessage
import eu.darken.capod.pods.core.apple.aap.protocol.AapPacket
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.pods.core.apple.aap.protocol.AapSleepEvent
import eu.darken.capod.pods.core.apple.aap.protocol.ConversationAwarenessEvent
import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddy.Proto
import eu.darken.capod.pods.core.apple.aap.protocol.StemPressEvent
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.reflect.KClass

class AapSessionEngineTest : BaseTest() {

    /**
     * Wall clock the engine reads. Advanceable because classification of a listening mode echo
     * depends on how long the device took to answer, so tests must be able to simulate a reply
     * that is slow enough to be a real mode change rather than a refusal.
     */
    private var fakeNowMs = 1000L

    private val timeSource = mockk<TimeSource> {
        every { now() } answers { Instant.ofEpochMilli(fakeNowMs) }
        every { currentTimeMillis() } answers { fakeNowMs }
        every { elapsedRealtime() } answers { fakeNowMs }
    }

    /** Simulate the device taking a realistic amount of time to answer a mode change. */
    private fun elapseChangeLatency() {
        fakeNowMs += AapOutboundController.ANC_CHANGE_LATENCY_MIN_MS + 400L
    }

    private fun dummyMessage(commandType: Int = 0x0009): AapMessage {
        val header = byteArrayOf(0x04, 0x00, 0x02, 0x00)
        val cmdBytes = byteArrayOf((commandType and 0xFF).toByte(), ((commandType shr 8) and 0xFF).toByte())
        val raw = header + cmdBytes
        return AapMessage(raw = raw, commandType = commandType, payload = ByteArray(0))
    }

    @Suppress("UNCHECKED_CAST")
    private fun settingPair(setting: AapSetting): Pair<KClass<out AapSetting>, AapSetting> =
        setting::class as KClass<out AapSetting> to setting

    /** Build a profile mock with all decode methods stubbed. Does NOT mock encodeCommand (sealed class). */
    private fun mockProfile(block: AapDeviceProfile.() -> Unit = {}): AapDeviceProfile = mockk {
        every { decodeStemPress(any()) } returns null
        every { decodeBattery(any()) } returns null
        every { decodePrivateKeyResponse(any()) } returns null
        every { decodeDeviceInfo(any()) } returns null
        every { decodeCaseInfo(any()) } returns null
        every { decodeSleepEvent(any()) } returns null
        every { decodeDynamicEndOfChargeEvent(any()) } returns null
        every { decodeSetting(any()) } returns null
        every { encodeHandshake() } returns ByteArray(10)
        every { encodeNotificationEnable() } returns emptyList()
        every { encodeInitExt() } returns ByteArray(10)
        every { encodePrivateKeyRequest() } returns null
        every { encodeCaseInfoRequest() } returns null
        block()
    }

    private fun createEngine(
        profile: AapDeviceProfile = mockProfile(),
    ): AapSessionEngine = AapSessionEngine(profile, timeSource)

    private fun AapSessionEngine.startReady(scope: TestScope) {
        start(scope)
        onHandshakeSent()
        // Non-0x0009 message triggers HANDSHAKING → READY
        processMessage(dummyMessage(commandType = 0x0002))
    }

    private val allAncModes = listOf(
        AapSetting.AncMode.Value.OFF,
        AapSetting.AncMode.Value.ON,
        AapSetting.AncMode.Value.TRANSPARENCY,
        AapSetting.AncMode.Value.ADAPTIVE,
    )

    /** A ready engine with one pod in ear, recording what it sends and what it reports as rejected. */
    private inner class AncHarness(scope: TestScope, initialMode: AapSetting.AncMode.Value?, inEar: Boolean = true) {
        private var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
        private var nextStemPress: StemPressEvent? = null
        val engine = AapSessionEngine(
            mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
                every { decodeStemPress(any()) } answers { nextStemPress }
            },
            timeSource,
        )
        val sent = mutableListOf<AapCommand>()
        val rejected = mutableListOf<AapCommand>()

        init {
            engine.startReady(scope)
            scope.backgroundScope.launch { engine.settingRejected.collect { rejected += it } }
            earDetection(inEar)
            if (initialMode != null) reportAnc(initialMode)
        }

        fun earDetection(inEar: Boolean) = report(
            AapSetting.EarDetection(
                primaryPod = if (inEar) AapSetting.EarDetection.PodPlacement.IN_EAR else AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
            )
        )

        fun reportAnc(mode: AapSetting.AncMode.Value) = report(AapSetting.AncMode(current = mode, supported = allAncModes))

        fun stemPress() {
            nextStemPress = StemPressEvent(pressType = StemPressEvent.PressType.LONG, bud = StemPressEvent.Bud.LEFT)
            engine.processMessage(dummyMessage())
            nextStemPress = null
        }

        suspend fun send(command: AapCommand) = engine.send(command) { sent += it }

        val current: AapSetting.AncMode.Value? get() = engine.state.value.setting<AapSetting.AncMode>()?.current

        private fun report(setting: AapSetting) {
            nextSetting = settingPair(setting)
            engine.processMessage(dummyMessage())
            nextSetting = null
        }
    }

    private fun adaptive() = AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)

    // ── Lifecycle ───────────────────────────────────────────

    @Nested
    inner class LifecycleTests {

        @Test
        fun `start sets CONNECTING`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.CONNECTING
        }

        @Test
        fun `onHandshakeSent sets HANDSHAKING`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.HANDSHAKING
        }

        @Test
        fun `reset clears to DISCONNECTED`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()
            engine.reset()

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
        }

        @Test
        fun `wasEverReady is false until READY then true`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.wasEverReady shouldBe false
            engine.onHandshakeSent()
            engine.wasEverReady shouldBe false

            // First non-CONTROL message during HANDSHAKING → READY
            engine.processMessage(dummyMessage(commandType = 0x0002))
            engine.wasEverReady shouldBe true
        }

        @Test
        fun `wasEverReady survives reset`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()
            engine.processMessage(dummyMessage(commandType = 0x0002))
            engine.wasEverReady shouldBe true

            engine.reset()

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
            // Consumers read this at disconnect time — reset must not clear it.
            engine.wasEverReady shouldBe true
        }

        @Test
        fun `reset is idempotent`() {
            val engine = createEngine()

            engine.reset()
            engine.reset()

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
        }

        @Test
        fun `reset cancels pending runtime timers`() = runTest(UnconfinedTestDispatcher()) {
            val supportedModes = listOf(
                AapSetting.AncMode.Value.ON,
                AapSetting.AncMode.Value.TRANSPARENCY,
            )
            var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
            val profile = mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(this as TestScope)
            engine.onHandshakeSent()

            nextSetting = settingPair(
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                )
            )
            engine.processMessage(dummyMessage(commandType = 0x0002))

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ON,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.TRANSPARENCY,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            engine.reset()
            advanceTimeBy(1600L)

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
            engine.state.value.setting<AapSetting.AncMode>().shouldBeNull()
        }

        @Test
        fun `first non-0x0009 message transitions HANDSHAKING to READY`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()
            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.HANDSHAKING

            engine.processMessage(dummyMessage(commandType = 0x0002))

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.READY
        }

        @Test
        fun `0x0009 message does NOT trigger READY transition`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()

            engine.processMessage(dummyMessage(commandType = 0x0009))

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.HANDSHAKING
        }

        @Test
        fun `Connect Response with status=0 stores features bitmask`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()

            val packet = AapPacket.ConnectResponse(
                raw = ByteArray(18),
                service = 0x0004,
                status = 0x0000,
                major = 0x0001,
                minor = 0x0003,
                features = 0xE251_0004_E1B1_0004UL,
            )
            engine.processConnectResponse(packet)

            engine.state.value.negotiatedFeatures shouldBe 0xE251_0004_E1B1_0004UL
            engine.state.value.connectResponseStatus shouldBe 0
            engine.state.value.lastMessageAt.shouldNotBeNull()
        }

        @Test
        fun `Connect Response with non-zero status tears down the session`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()
            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.HANDSHAKING

            val packet = AapPacket.ConnectResponse(
                raw = ByteArray(18),
                service = 0x0004,
                status = 0x0001,
                major = 0x0001,
                minor = 0x0003,
                features = 0xFFFFFFFFFFFFFFFFUL,
            )
            engine.processConnectResponse(packet)

            // Hard protocol rejection: fast-fail to DISCONNECTED instead of waiting out the watchdog.
            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
            engine.state.value.negotiatedFeatures.shouldBeNull()
        }
    }

    // ── Send path ───────────────────────────────────────────

    @Nested
    inner class SendPathTests {

        @Test
        fun `send queues when no pod in ear`() = runTest(UnconfinedTestDispatcher()) {
            val engine = createEngine()
            engine.startReady(this as TestScope)

            // Put ear detection showing pods in case
            val earState = engine.state.value.withSetting(
                AapSetting.EarDetection::class,
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                ),
            )
            // We need to set the state with ear detection — do it by processing a setting message
            val profile = mockProfile {
                every { decodeSetting(any()) } returns (AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                ))
            }
            val engineWithEar = AapSessionEngine(profile, timeSource)
            engineWithEar.startReady(this as TestScope)

            // Force ear detection into state via processMessage
            engineWithEar.processMessage(dummyMessage())

            var sendCount = 0
            engineWithEar.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)) { sendCount++ }

            sendCount shouldBe 0 // Not sent, queued
            engineWithEar.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE
            engineWithEar.state.value.pendingSettingsCount shouldBe 1
        }

        @Test
        fun `send bypasses ear gate for SetDynamicEndOfCharge`() = runTest(UnconfinedTestDispatcher()) {
            // Unlike most settings, the charge-cap toggle is used while pods sit in the
            // closed case. Queueing it until worn would make the toggle look broken.
            val profile = mockProfile {
                every { decodeSetting(any()) } returns (AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                ))
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)
            engine.processMessage(dummyMessage()) // Set ear detection to IN_CASE

            val sentCommands = mutableListOf<AapCommand>()
            engine.send(AapCommand.SetDynamicEndOfCharge(false)) { sentCommands.add(it) }

            sentCommands shouldBe listOf(AapCommand.SetDynamicEndOfCharge(false))
            engine.state.value.pendingSettingsCount shouldBe 0
        }

        @Test
        fun `send bypasses ear gate for heart-rate stream control`() = runTest(UnconfinedTestDispatcher()) {
            val profile = mockProfile {
                every { decodeSetting(any()) } returns (AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                ))
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)
            engine.processMessage(dummyMessage()) // Set ear detection to IN_CASE

            val sentCommands = mutableListOf<AapCommand>()
            val commands = listOf(
                AapCommand.SetHeartRateMonitor(true),
                AapCommand.HeartRateStream(serviceId = 20, sequence = 1, start = true),
                AapCommand.HeartRateStream(serviceId = 20, sequence = 2, start = false),
            )
            commands.forEach { command -> engine.send(command) { sentCommands.add(it) } }

            sentCommands shouldBe commands
            engine.state.value.pendingSettingsCount shouldBe 0
        }

        @Test
        fun `send immediate when pod in ear`() = runTest(UnconfinedTestDispatcher()) {
            val profile = mockProfile {
                every { decodeSetting(any()) } returns (AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                ))
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)
            engine.processMessage(dummyMessage()) // Set ear detection

            var sentCommands = mutableListOf<AapCommand>()
            engine.send(AapCommand.SetConversationalAwareness(true)) { sentCommands.add(it) }

            sentCommands.size shouldBe 1
            engine.state.value.pendingSettingsCount shouldBe 0
        }

        @Test
        fun `send after reset fails without waiting for an in-flight send`() = runTest(UnconfinedTestDispatcher()) {
            val engine = createEngine()
            engine.startReady(this as TestScope)
            val writeStarted = CompletableDeferred<Unit>()
            val inFlight = launch {
                engine.send(AapCommand.SetDynamicEndOfCharge(true)) {
                    writeStarted.complete(Unit)
                    awaitCancellation()
                }
            }
            writeStarted.await()
            engine.reset()

            shouldThrow<IllegalStateException> {
                engine.send(AapCommand.SetDynamicEndOfCharge(false)) { }
            }.message shouldBe "Cannot send command without an active session scope"
            inFlight.cancel()
        }

        @Test
        fun `SetCustomEq is rejected while the device has not reported an equalizer`() =
            runTest(UnconfinedTestDispatcher()) {
                val engine = createEngine()
                engine.startReady(this as TestScope)
                val rejected = mutableListOf<AapCommand>()
                val collector = launch { engine.settingRejected.collect { rejected.add(it) } }

                val sent = mutableListOf<AapCommand>()
                val command = AapCommand.SetCustomEq(enabled = true, low = 50, mid = 50, high = 50)
                engine.send(command) { sent.add(it) }

                sent shouldBe emptyList()
                rejected shouldBe listOf(command)
                engine.state.value.setting<AapSetting.CustomEq>() shouldBe null
                engine.state.value.pendingSettingsCount shouldBe 0
                collector.cancel()
            }

        @Test
        fun `SetCustomEq is sent once the device reported an equalizer`() = runTest(UnconfinedTestDispatcher()) {
            val reported = AapSetting.CustomEq(enabled = false, low = 50, mid = 50, high = 50)
            val profile = mockProfile {
                every { decodeSetting(any()) } returns (AapSetting.CustomEq::class as KClass<out AapSetting> to reported)
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)
            engine.processMessage(dummyMessage())

            val sent = mutableListOf<AapCommand>()
            val command = AapCommand.SetCustomEq(enabled = true, low = 70, mid = 50, high = 50)
            engine.send(command) { sent.add(it) }

            sent shouldBe listOf(command)
        }

        @Test
        fun `a send bound to another session is refused`() = runTest(UnconfinedTestDispatcher()) {
            val engine = createEngine()
            engine.startReady(this as TestScope)
            val sessionId = engine.state.value.sessionId.shouldNotBeNull()

            val sent = mutableListOf<AapCommand>()
            val command = AapCommand.SetConversationalAwareness(true)
            shouldThrow<IllegalStateException> {
                engine.send(command, expectedSessionId = sessionId + 1) { sent.add(it) }
            }
            sent shouldBe emptyList()

            engine.send(command, expectedSessionId = sessionId) { sent.add(it) }
            sent shouldBe listOf(command)
        }

        @Test
        fun `every session gets a new id and a reset clears it`() = runTest(UnconfinedTestDispatcher()) {
            val engine = createEngine()
            engine.startReady(this as TestScope)
            val first = engine.state.value.sessionId.shouldNotBeNull()

            engine.reset()
            engine.state.value.sessionId shouldBe null

            engine.startReady(this as TestScope)
            engine.state.value.sessionId shouldNotBe first
        }

        @Test
        fun `flush with ANC plus later setting keeps ANC recent and verifies ANC first`() =
            runTest(UnconfinedTestDispatcher()) {
                val ancSetting = AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ON,
                    supported = listOf(AapSetting.AncMode.Value.ON, AapSetting.AncMode.Value.ADAPTIVE),
                )
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.startReady(this as TestScope)

                nextSetting = AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                )
                engine.processMessage(dummyMessage())

                nextSetting = AapSetting.AncMode::class as KClass<out AapSetting> to ancSetting
                engine.processMessage(dummyMessage())

                nextSetting =
                    AapSetting.ConversationalAwareness::class as KClass<out AapSetting> to
                            AapSetting.ConversationalAwareness(enabled = false)
                engine.processMessage(dummyMessage())

                val sentCommands = mutableListOf<AapCommand>()
                val sendRaw: suspend (AapCommand) -> Unit = { sentCommands += it }

                engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE), sendRaw = sendRaw)
                engine.send(AapCommand.SetConversationalAwareness(true), sendRaw = sendRaw)

                engine.state.value.pendingSettingsCount shouldBe 2
                engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE

                nextSetting = AapSetting.EarDetection::class as KClass<out AapSetting> to AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                )
                engine.processMessage(dummyMessage())
                runCurrent()

                sentCommands.size shouldBe 2
                sentCommands[0] shouldBe AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)
                sentCommands[1] shouldBe AapCommand.SetConversationalAwareness(true)
                engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE

                nextSetting = AapSetting.AncMode::class as KClass<out AapSetting> to
                        ancSetting.copy(current = AapSetting.AncMode.Value.ON)
                engine.processMessage(dummyMessage())

                // This would still be ADAPTIVE if the mixed flush path lost the ANC send marker and debounced.
                engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ON
                engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE

                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS + 100L)

                sentCommands.size shouldBe 3
                sentCommands[2] shouldBe AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)
                engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE
            }
    }

    // ── Message processing — state merge ────────────────────

    @Nested
    inner class MessageProcessingTests {

        @Test
        fun `battery decode merges into state and filters DISCONNECTED`() {
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns null
                every { decodeBattery(any()) } returns mapOf(
                    AapPodState.BatteryType.LEFT to AapPodState.Battery(AapPodState.BatteryType.LEFT, 0.85f, AapPodState.ChargingState.NOT_CHARGING),
                    AapPodState.BatteryType.CASE to AapPodState.Battery(AapPodState.BatteryType.CASE, 0f, AapPodState.ChargingState.DISCONNECTED),
                )
            }
            val engine = AapSessionEngine(profile, timeSource)
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.start(scope)
            engine.onHandshakeSent()

            engine.processMessage(dummyMessage())

            engine.state.value.batteryLeft shouldBe 0.85f
            engine.state.value.batteryCase.shouldBeNull() // DISCONNECTED filtered
        }

        @Test
        fun `decoded battery message transitions HANDSHAKING to READY`() {
            val profile = mockProfile {
                every { decodeBattery(any()) } returns mapOf(
                    AapPodState.BatteryType.LEFT to AapPodState.Battery(
                        AapPodState.BatteryType.LEFT,
                        0.85f,
                        AapPodState.ChargingState.NOT_CHARGING,
                    ),
                )
            }
            val engine = AapSessionEngine(profile, timeSource)
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.start(scope)
            engine.onHandshakeSent()

            engine.processMessage(dummyMessage(commandType = 0x0002))

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.READY
            engine.state.value.batteryLeft shouldBe 0.85f
        }

        @Test
        fun `setting decode merges into state`() {
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns null
                every { decodeBattery(any()) } returns null
                every { decodePrivateKeyResponse(any()) } returns null
                every { decodeDeviceInfo(any()) } returns null
                every { decodeSetting(any()) } returns (AapSetting.ToneVolume::class to AapSetting.ToneVolume(level = 75))
            }
            val engine = AapSessionEngine(profile, timeSource)
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.start(scope)
            engine.onHandshakeSent()

            engine.processMessage(dummyMessage(commandType = 0x0002)) // triggers READY + processes setting

            engine.state.value.setting<AapSetting.ToneVolume>()!!.level shouldBe 75
        }

        private fun engineAfterSettings(vararg settings: AapSetting): AapSessionEngine {
            val profile = mockProfile {
                every { decodeSetting(any()) } returnsMany settings.map { settingPair(it) }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(TestScope(UnconfinedTestDispatcher()))
            engine.onHandshakeSent()
            repeat(settings.size) { engine.processMessage(dummyMessage(commandType = 0x0002)) }
            return engine
        }

        @Test
        fun `mirrored ear detection clears PrimaryPod`() {
            val engine = engineAfterSettings(
                AapSetting.PrimaryPod(AapSetting.PrimaryPod.Pod.LEFT),
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                ),
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                ),
            )

            engine.state.value.aapPrimaryPod.shouldBeNull()
        }

        @Test
        fun `repeated symmetric ear detection keeps PrimaryPod`() {
            val bothOut = AapSetting.EarDetection(
                primaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
            )
            val engine = engineAfterSettings(
                AapSetting.PrimaryPod(AapSetting.PrimaryPod.Pod.LEFT),
                bothOut,
                bothOut,
            )

            engine.state.value.aapPrimaryPod shouldBe AapSetting.PrimaryPod(AapSetting.PrimaryPod.Pod.LEFT)
        }

        @Test
        fun `stem press emits event`() = runTest(UnconfinedTestDispatcher()) {
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns StemPressEvent(
                    pressType = StemPressEvent.PressType.SINGLE,
                    bud = StemPressEvent.Bud.LEFT,
                )
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(this as TestScope)

            var emitted: StemPressEvent? = null
            val job = launch {
                emitted = engine.stemPressEvents.first()
            }

            engine.processMessage(dummyMessage())
            job.join()

            emitted.shouldNotBeNull()
            emitted!!.pressType shouldBe StemPressEvent.PressType.SINGLE
        }

        @Test
        fun `sleep event emits event alongside hex log`() = runTest(UnconfinedTestDispatcher()) {
            val payload = byteArrayOf(0x01, 0x02, 0x03, 0x04)
            val profile = mockProfile {
                every { decodeSleepEvent(any()) } returns AapSleepEvent(rawPayload = payload)
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(this as TestScope)

            var emitted: AapSleepEvent? = null
            val job = launch {
                emitted = engine.sleepEvents.first()
            }

            engine.processMessage(dummyMessage(commandType = 0x0057))
            job.join()

            emitted.shouldNotBeNull()
            emitted!!.rawPayload shouldBe payload
        }
    }

    // ── Conversational Awareness ─────────────────────────────

    @Nested
    inner class ConversationalAwarenessTests {

        private fun caProfile(status: Int) = mockProfile {
            every { decodeSetting(any()) } returns settingPair(
                AapSetting.ConversationalAwarenessState(
                    speaking = status in ConversationAwarenessEvent.SPEAKING_STATUSES,
                    rawValue = status,
                ),
            )
        }

        private suspend fun TestScope.firstEventFor(status: Int): ConversationAwarenessEvent {
            val engine = AapSessionEngine(caProfile(status), timeSource)
            engine.start(this)
            var emitted: ConversationAwarenessEvent? = null
            val job = launch { emitted = engine.conversationalAwarenessEvents.first() }
            engine.processMessage(dummyMessage(commandType = 0x004B))
            job.join()
            return emitted!!
        }

        @Test
        fun `status 1 and 2 emit START`() = runTest(UnconfinedTestDispatcher()) {
            firstEventFor(1) shouldBe ConversationAwarenessEvent.START
            firstEventFor(2) shouldBe ConversationAwarenessEvent.START
        }

        @Test
        fun `status 5 emits RESUME`() = runTest(UnconfinedTestDispatcher()) {
            // 5 = speech resumed after a pause (bursty talking cycles 3,5,3,5,…); NOT a terminal.
            // Labelled captures across Pro 3 + Pro 2 USB-C show 5 only ever inside an active
            // conversation, never ending one. Misreading it as STOP was the premature-resume bug.
            firstEventFor(5) shouldBe ConversationAwarenessEvent.RESUME
        }

        @Test
        fun `terminal statuses 6, 8 and 9 emit STOP`() = runTest(UnconfinedTestDispatcher()) {
            // The usual terminal is the 8→9 pair (both pods; also emitted by pod removal / case-close).
            // 6 is a standalone terminal seen live on Pro 2 USB-C fw …6814.
            firstEventFor(6) shouldBe ConversationAwarenessEvent.STOP
            firstEventFor(8) shouldBe ConversationAwarenessEvent.STOP
            firstEventFor(9) shouldBe ConversationAwarenessEvent.STOP
        }

        @Test
        fun `transitional and unknown statuses emit HOLD (stay engaged)`() = runTest(UnconfinedTestDispatcher()) {
            // Must never resume immediately on these — they arm the short wind-down fuse instead.
            // 3 = pause, 0x0B/4 = wind-down, 7 = abort; any unknown value defaults to HOLD.
            firstEventFor(3) shouldBe ConversationAwarenessEvent.HOLD
            firstEventFor(4) shouldBe ConversationAwarenessEvent.HOLD
            firstEventFor(0x0B) shouldBe ConversationAwarenessEvent.HOLD
            firstEventFor(7) shouldBe ConversationAwarenessEvent.HOLD
            firstEventFor(0) shouldBe ConversationAwarenessEvent.HOLD
            firstEventFor(0xFF) shouldBe ConversationAwarenessEvent.HOLD
        }
    }

    // ── Inference ───────────────────────────────────────────

    @Nested
    inner class InferenceTests {

        @Test
        fun `startup OFF while no pod is in ear does not infer AllowOffOption true`() =
            runTest(UnconfinedTestDispatcher()) {
                val supportedModes = listOf(
                    AapSetting.AncMode.Value.OFF,
                    AapSetting.AncMode.Value.ON,
                    AapSetting.AncMode.Value.ADAPTIVE,
                )
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.start(this as TestScope)
                engine.onHandshakeSent()

                nextSetting = settingPair(
                    AapSetting.AncMode(
                        current = AapSetting.AncMode.Value.OFF,
                        supported = supportedModes,
                    )
                )
                engine.processMessage(dummyMessage(commandType = 0x0002))
                engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()

                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.IN_CASE,
                    )
                )
                engine.processMessage(dummyMessage())
                advanceTimeBy(1600L)
                engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()

                nextSetting = settingPair(
                    AapSetting.AncMode(
                        current = AapSetting.AncMode.Value.ADAPTIVE,
                        supported = supportedModes,
                    )
                )
                engine.processMessage(dummyMessage())
                advanceTimeBy(1600L)
                engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()
            }

        @Test
        fun `stable in-ear OFF infers AllowOffOption true after delay`() = runTest(UnconfinedTestDispatcher()) {
            val supportedModes = listOf(
                AapSetting.AncMode.Value.OFF,
                AapSetting.AncMode.Value.ON,
                AapSetting.AncMode.Value.ADAPTIVE,
            )
            var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
            val profile = mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(this as TestScope)
            engine.onHandshakeSent()

            nextSetting = settingPair(
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                )
            )
            engine.processMessage(dummyMessage(commandType = 0x0002))

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.OFF,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())
            engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()

            advanceTimeBy(1600L)
            engine.state.value.setting<AapSetting.AllowOffOption>()?.enabled shouldBe true
        }

        @Test
        fun `later non-OFF ANC update cancels pending AllowOffOption true inference`() =
            runTest(UnconfinedTestDispatcher()) {
                val supportedModes = listOf(
                    AapSetting.AncMode.Value.OFF,
                    AapSetting.AncMode.Value.ON,
                    AapSetting.AncMode.Value.ADAPTIVE,
                )
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.start(this as TestScope)
                engine.onHandshakeSent()

                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                    )
                )
                engine.processMessage(dummyMessage(commandType = 0x0002))

                nextSetting = settingPair(
                    AapSetting.AncMode(
                        current = AapSetting.AncMode.Value.OFF,
                        supported = supportedModes,
                    )
                )
                engine.processMessage(dummyMessage())

                advanceTimeBy(500L)
                nextSetting = settingPair(
                    AapSetting.AncMode(
                        current = AapSetting.AncMode.Value.ADAPTIVE,
                        supported = supportedModes,
                    )
                )
                engine.processMessage(dummyMessage())

                advanceTimeBy(1600L)
                engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()
                engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
            }

        @Test
        fun `contradicting OFF report during a pending ANC request blocks AllowOff inference`() =
            runTest(UnconfinedTestDispatcher()) {
                val supportedModes = listOf(
                    AapSetting.AncMode.Value.OFF,
                    AapSetting.AncMode.Value.ON,
                    AapSetting.AncMode.Value.ADAPTIVE,
                )
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.startReady(this as TestScope)

                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                    )
                )
                engine.processMessage(dummyMessage())

                nextSetting = settingPair(
                    AapSetting.AncMode(current = AapSetting.AncMode.Value.ON, supported = supportedModes)
                )
                engine.processMessage(dummyMessage())

                engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)) { }

                // AirPods Pro 3 firmware answering an ADAPTIVE write with OFF. Must not be taken as
                // evidence that OFF is a permitted mode.
                nextSetting = settingPair(
                    AapSetting.AncMode(current = AapSetting.AncMode.Value.OFF, supported = supportedModes)
                )
                engine.processMessage(dummyMessage())

                advanceTimeBy(1600L)
                engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()
            }

        @Test
        fun `unsolicited OFF after a contradicted one still infers AllowOffOption true`() =
            runTest(UnconfinedTestDispatcher()) {
                val supportedModes = listOf(
                    AapSetting.AncMode.Value.OFF,
                    AapSetting.AncMode.Value.ON,
                    AapSetting.AncMode.Value.ADAPTIVE,
                )
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.startReady(this as TestScope)

                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                    )
                )
                engine.processMessage(dummyMessage())

                nextSetting = settingPair(
                    AapSetting.AncMode(current = AapSetting.AncMode.Value.ON, supported = supportedModes)
                )
                engine.processMessage(dummyMessage())

                engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)) { }
                nextSetting = settingPair(
                    AapSetting.AncMode(current = AapSetting.AncMode.Value.OFF, supported = supportedModes)
                )
                engine.processMessage(dummyMessage())

                // Let the request finish failing, so nothing of ours is outstanding any more.
                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)
                engine.state.value.pendingAncMode.shouldBeNull()

                // Now a genuine switch into OFF (stem press / another phone) must still train it.
                nextSetting = settingPair(
                    AapSetting.AncMode(current = AapSetting.AncMode.Value.OFF, supported = supportedModes)
                )
                engine.processMessage(dummyMessage())

                advanceTimeBy(1600L)
                engine.state.value.setting<AapSetting.AllowOffOption>()?.enabled shouldBe true
            }

        @Test
        fun `Pro 3 answering Adaptive with Off after a confirmed Transparency write keeps Adaptive`() =
            runTest(UnconfinedTestDispatcher()) {
                // CAPOD-31, AirPods Pro 3 (A3064), cycle mask 0x0E:
                //   SEND 0D 03 -> MSG 0D 03
                //   SEND 0D 04 -> MSG 0D 01 -> "Divergence detected", SEND 0D 04 -> "Rejected after retry"
                val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

                h.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.TRANSPARENCY))
                elapseChangeLatency()
                h.reportAnc(AapSetting.AncMode.Value.TRANSPARENCY)

                fakeNowMs += 2000L
                advanceTimeBy(2000L)

                h.send(adaptive())
                elapseChangeLatency()
                h.reportAnc(AapSetting.AncMode.Value.OFF)
                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

                h.sent shouldBe listOf(AapCommand.SetAncMode(AapSetting.AncMode.Value.TRANSPARENCY), adaptive())
                h.rejected shouldBe emptyList()
                h.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
                h.engine.state.value.pendingAncMode.shouldBeNull()
                h.engine.state.value.setting<AapSetting.AllowOffOption>().shouldBeNull()
            }

        @Test
        fun `Off answer at exactly the change latency keeps Adaptive`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(adaptive())
            fakeNowMs += AapOutboundController.ANC_CHANGE_LATENCY_MIN_MS
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.sent shouldBe listOf(adaptive())
            h.rejected shouldBe emptyList()
            h.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
        }

        @Test
        fun `Off answer just under the change latency is a refusal`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(adaptive())
            fakeNowMs += AapOutboundController.ANC_CHANGE_LATENCY_MIN_MS - 1
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.sent shouldBe listOf(adaptive(), adaptive())
            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
            h.engine.state.value.pendingAncMode.shouldBeNull()
        }

        @Test
        fun `Off answer is a refusal when the pods were already Off`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.OFF)

            h.send(adaptive())
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
        }

        @Test
        fun `slow third-mode answers other than Off for Adaptive are refusals`() = runTest(UnconfinedTestDispatcher()) {
            val transparencyAnsweredWithOff = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)
            val transparency = AapCommand.SetAncMode(AapSetting.AncMode.Value.TRANSPARENCY)
            transparencyAnsweredWithOff.send(transparency)
            elapseChangeLatency()
            transparencyAnsweredWithOff.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            transparencyAnsweredWithOff.rejected shouldBe listOf(transparency)
            transparencyAnsweredWithOff.current shouldBe AapSetting.AncMode.Value.OFF

            val adaptiveAnsweredWithTransparency = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)
            adaptiveAnsweredWithTransparency.send(adaptive())
            elapseChangeLatency()
            adaptiveAnsweredWithTransparency.reportAnc(AapSetting.AncMode.Value.TRANSPARENCY)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            adaptiveAnsweredWithTransparency.rejected shouldBe listOf(adaptive())
            adaptiveAnsweredWithTransparency.current shouldBe AapSetting.AncMode.Value.TRANSPARENCY
        }

        @Test
        fun `a newer report after the Off echo ends verification without overwriting it`() =
            runTest(UnconfinedTestDispatcher()) {
                val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

                h.send(adaptive())
                elapseChangeLatency()
                h.reportAnc(AapSetting.AncMode.Value.OFF)
                fakeNowMs += 600L
                h.reportAnc(AapSetting.AncMode.Value.TRANSPARENCY)
                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

                h.sent shouldBe listOf(adaptive())
                h.rejected shouldBe emptyList()
                h.current shouldBe AapSetting.AncMode.Value.TRANSPARENCY
                h.engine.state.value.pendingAncMode.shouldBeNull()
            }

        @Test
        fun `only the first report after the write counts as its answer`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(adaptive())
            fakeNowMs += 40L
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.sent shouldBe listOf(adaptive(), adaptive())
            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
        }

        @Test
        fun `a retry is judged against the mode the pods were in when it was sent`() =
            runTest(UnconfinedTestDispatcher()) {
                val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

                h.send(adaptive())
                fakeNowMs += 40L
                h.reportAnc(AapSetting.AncMode.Value.OFF)
                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS + 100L)

                // The retry starts from OFF, so another OFF is the pods staying put.
                elapseChangeLatency()
                h.reportAnc(AapSetting.AncMode.Value.OFF)
                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS + 100L)

                h.sent shouldBe listOf(adaptive(), adaptive())
                h.rejected shouldBe listOf(adaptive())
                h.current shouldBe AapSetting.AncMode.Value.OFF
            }

        @Test
        fun `a retry is not judged on the first attempt's answer`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(adaptive())
            fakeNowMs += 40L
            h.reportAnc(AapSetting.AncMode.Value.TRANSPARENCY)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS + 100L)

            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS + 100L)

            h.sent shouldBe listOf(adaptive(), adaptive())
            h.rejected shouldBe emptyList()
            h.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
        }

        @Test
        fun `a superseded Adaptive write is not reinterpreted`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.OFF))
            h.send(adaptive())
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
        }

        @Test
        fun `a stem press during the Adaptive write prevents reinterpretation`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)

            h.send(adaptive())
            h.stemPress()
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
        }

        @Test
        fun `a report arriving before the write completed is not its answer`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)
            val writeDone = CompletableDeferred<Unit>()

            launch { h.engine.send(adaptive()) { writeDone.await(); h.sent += it } }
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            writeDone.complete(Unit)
            runCurrent()
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.sent shouldBe listOf(adaptive(), adaptive())
            h.rejected shouldBe listOf(adaptive())
        }

        @Test
        fun `answer latency is measured from when the write completed`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON)
            val writeDone = CompletableDeferred<Unit>()

            launch { h.engine.send(adaptive()) { writeDone.await(); h.sent += it } }
            fakeNowMs += 800L
            writeDone.complete(Unit)
            runCurrent()
            fakeNowMs += 40L
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.rejected shouldBe listOf(adaptive())
            h.current shouldBe AapSetting.AncMode.Value.OFF
        }

        @Test
        fun `Off answer to an Adaptive write flushed on ear-in keeps Adaptive`() = runTest(UnconfinedTestDispatcher()) {
            val h = AncHarness(this, initialMode = AapSetting.AncMode.Value.ON, inEar = false)

            h.send(AapCommand.SetListeningModeCycle(0x0E))
            h.send(adaptive())
            h.sent shouldBe emptyList()

            h.earDetection(inEar = true)
            runCurrent()
            elapseChangeLatency()
            h.reportAnc(AapSetting.AncMode.Value.OFF)
            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)

            h.sent shouldBe listOf(AapCommand.SetListeningModeCycle(0x0E), adaptive())
            h.rejected shouldBe emptyList()
            h.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
        }

        @Test
        fun `unrelated setting report does not prematurely confirm a non-ANC command`() =
            runTest(UnconfinedTestDispatcher()) {
                var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
                val profile = mockProfile {
                    every { decodeSetting(any()) } answers { nextSetting }
                }
                val engine = AapSessionEngine(profile, timeSource)
                engine.startReady(this as TestScope)

                val rejected = mutableListOf<AapCommand>()
                val collectJob = launch { engine.settingRejected.collect { rejected += it } }

                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                    )
                )
                engine.processMessage(dummyMessage())

                nextSetting = settingPair(AapSetting.ConversationalAwareness(enabled = false))
                engine.processMessage(dummyMessage())

                engine.send(AapCommand.SetConversationalAwareness(true)) { }

                // An unrelated frame must not settle the outstanding verification: the optimistic
                // write already satisfies its predicate, so doing so would swallow the rejection.
                nextSetting = settingPair(
                    AapSetting.EarDetection(
                        primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                        secondaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    )
                )
                engine.processMessage(dummyMessage())

                // The device then contradicts the write.
                nextSetting = settingPair(AapSetting.ConversationalAwareness(enabled = false))
                engine.processMessage(dummyMessage())

                advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)
                rejected shouldBe listOf(AapCommand.SetConversationalAwareness(true))
                collectJob.cancel()
            }

        @Test
        fun `rejected OFF command infers AllowOffOption false`() = runTest(UnconfinedTestDispatcher()) {
            val supportedModes = listOf(
                AapSetting.AncMode.Value.OFF,
                AapSetting.AncMode.Value.ON,
                AapSetting.AncMode.Value.ADAPTIVE,
            )
            var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
            val profile = mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)

            nextSetting = settingPair(
                AapSetting.EarDetection(
                    primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                    secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
                )
            )
            engine.processMessage(dummyMessage())

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            nextSetting = settingPair(AapSetting.AllowOffOption(enabled = true))
            engine.processMessage(dummyMessage())

            val sentCommands = mutableListOf<AapCommand>()
            engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.OFF)) { sentCommands += it }

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)
            engine.state.value.pendingAncMode.shouldBeNull()
            engine.state.value.setting<AapSetting.AllowOffOption>()?.enabled shouldBe false
            sentCommands shouldBe listOf(
                AapCommand.SetAncMode(AapSetting.AncMode.Value.OFF),
                AapCommand.SetAncMode(AapSetting.AncMode.Value.OFF),
            )
        }

        @Test
        fun `rejected OFF command emits offRejected event`() = runTest(UnconfinedTestDispatcher()) {
            val supportedModes = listOf(
                AapSetting.AncMode.Value.OFF,
                AapSetting.AncMode.Value.ON,
                AapSetting.AncMode.Value.ADAPTIVE,
            )
            var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
            val profile = mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)

            val rejected = mutableListOf<Unit>()
            val collectJob = launch { engine.offRejected.collect { rejected += it } }

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.OFF)) { }

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)
            rejected.size shouldBe 1
            collectJob.cancel()
        }

        @Test
        fun `rejected non-OFF command does not emit offRejected`() = runTest(UnconfinedTestDispatcher()) {
            val supportedModes = listOf(
                AapSetting.AncMode.Value.OFF,
                AapSetting.AncMode.Value.ON,
                AapSetting.AncMode.Value.ADAPTIVE,
            )
            var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
            val profile = mockProfile {
                every { decodeSetting(any()) } answers { nextSetting }
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.startReady(this as TestScope)

            val rejected = mutableListOf<Unit>()
            val collectJob = launch { engine.offRejected.collect { rejected += it } }

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ON)) { }

            nextSetting = settingPair(
                AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ADAPTIVE,
                    supported = supportedModes,
                )
            )
            engine.processMessage(dummyMessage())

            advanceTimeBy(AapOutboundController.VERIFICATION_TIMEOUT_MS * 2 + 100L)
            rejected shouldBe emptyList()
            collectJob.cancel()
        }
    }


@Test
fun `matching ANC echo clears pending mode without optimistic current overwrite`() =
    runTest(UnconfinedTestDispatcher()) {
        val supportedModes = listOf(
            AapSetting.AncMode.Value.OFF,
            AapSetting.AncMode.Value.ON,
            AapSetting.AncMode.Value.ADAPTIVE,
        )
        var nextSetting: Pair<KClass<out AapSetting>, AapSetting>? = null
        val profile = mockProfile {
            every { decodeSetting(any()) } answers { nextSetting }
        }
        val engine = AapSessionEngine(profile, timeSource)
        engine.startReady(this as TestScope)

        nextSetting = settingPair(
            AapSetting.EarDetection(
                primaryPod = AapSetting.EarDetection.PodPlacement.IN_EAR,
                secondaryPod = AapSetting.EarDetection.PodPlacement.NOT_IN_EAR,
            )
        )
        engine.processMessage(dummyMessage())

        nextSetting = settingPair(
            AapSetting.AncMode(
                current = AapSetting.AncMode.Value.ON,
                supported = supportedModes,
            )
        )
        engine.processMessage(dummyMessage())

        val sentCommands = mutableListOf<AapCommand>()
        engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)) { sentCommands += it }

        engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE
        engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ON

        nextSetting = settingPair(
            AapSetting.AncMode(
                current = AapSetting.AncMode.Value.ADAPTIVE,
                supported = supportedModes,
            )
        )
        engine.processMessage(dummyMessage())

        engine.state.value.pendingAncMode.shouldBeNull()
        engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ADAPTIVE
        sentCommands shouldBe listOf(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE))
    }

    // ── ANC Debounce ────────────────────────────────────────

    @Nested
    inner class AncDebounceTests {

        @Test
        fun `first ANC mode applied immediately without debounce`() {
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns null
                every { decodeBattery(any()) } returns null
                every { decodePrivateKeyResponse(any()) } returns null
                every { decodeDeviceInfo(any()) } returns null
                every { decodeSetting(any()) } returns (AapSetting.AncMode::class to AapSetting.AncMode(
                    current = AapSetting.AncMode.Value.ON,
                    supported = listOf(AapSetting.AncMode.Value.ON),
                ))
            }
            val engine = AapSessionEngine(profile, timeSource)
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.start(scope)
            engine.onHandshakeSent()

            engine.processMessage(dummyMessage())

            // Applied immediately (first ANC mode, no debounce)
            engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ON
        }

        @Test
        fun `unsolicited ANC mode change is debounced`() = runTest(UnconfinedTestDispatcher()) {
            // Set up with an existing ANC mode and no recent send
            every { timeSource.currentTimeMillis() } returns 10000L // Well past any send

            val ancSetting = AapSetting.AncMode(
                current = AapSetting.AncMode.Value.ON,
                supported = listOf(AapSetting.AncMode.Value.ON, AapSetting.AncMode.Value.TRANSPARENCY),
            )
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns null
                every { decodeBattery(any()) } returns null
                every { decodePrivateKeyResponse(any()) } returns null
                every { decodeDeviceInfo(any()) } returns null
                every { decodeSetting(any()) } returns (AapSetting.AncMode::class as KClass<out AapSetting> to ancSetting.copy(
                    current = AapSetting.AncMode.Value.TRANSPARENCY
                ))
            }
            val engine = AapSessionEngine(profile, timeSource)
            engine.start(this as TestScope)
            engine.onHandshakeSent()

            // First message: set initial ANC mode (no debounce for first)
            every { profile.decodeSetting(any()) } returns (AapSetting.AncMode::class as KClass<out AapSetting> to ancSetting)
            engine.processMessage(dummyMessage(commandType = 0x0002)) // triggers READY + first ANC

            engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ON

            // Second message: unsolicited change — should be debounced
            every { profile.decodeSetting(any()) } returns (AapSetting.AncMode::class as KClass<out AapSetting> to ancSetting.copy(
                current = AapSetting.AncMode.Value.TRANSPARENCY
            ))
            engine.processMessage(dummyMessage())

            // Not yet applied (debounced)
            engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.ON

            // After 1500ms debounce
            advanceTimeBy(1600L)
            engine.state.value.setting<AapSetting.AncMode>()!!.current shouldBe AapSetting.AncMode.Value.TRANSPARENCY
        }
    }

    // ── HID descriptor handling ─────────────────────────────

    @Nested
    inner class HidDescriptorTests {

        private fun hidMessage(payload: ByteArray): AapMessage {
            val header = byteArrayOf(0x04, 0x00, (payload.size and 0xFF).toByte(), ((payload.size shr 8) and 0xFF).toByte())
            val cmdBytes = byteArrayOf(0x17, 0x00)
            val raw = header + cmdBytes + payload
            return AapMessage(raw = raw, commandType = 0x0017, payload = payload)
        }

        private fun hexToBytes(hex: String): ByteArray =
            hex.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

        @Test
        fun `0x0017 during HANDSHAKING triggers READY transition`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())

            engine.start(scope)
            engine.onHandshakeSent()
            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.HANDSHAKING

            engine.processMessage(hidMessage(hexToBytes("00 04 00 00 01 00 FF")))

            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.READY
        }

        @Test
        fun `0x0017 refreshes lastMessageAt`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.startReady(scope)

            engine.state.value.lastMessageAt.shouldNotBeNull()
            val before = engine.state.value.lastMessageAt

            every { timeSource.now() } returns Instant.ofEpochMilli(5000L)

            val fill = ByteArray(65) { 0xFF.toByte() }
            val descriptor = hexToBytes("00 04 00 00 44 00 01 A1 81") + fill
            engine.processMessage(hidMessage(descriptor))

            engine.state.value.lastMessageAt shouldBe Instant.ofEpochMilli(5000L)
        }

        @Test
        fun `malformed 0x0017 payload does not throw`() {
            val engine = createEngine()
            val scope = TestScope(UnconfinedTestDispatcher())
            engine.startReady(scope)

            engine.processMessage(hidMessage(ByteArray(0)))
            engine.processMessage(hidMessage(hexToBytes("AB CD")))
            engine.processMessage(hidMessage(hexToBytes("00 04 00 00 44 00")))
        }

        @Test
        fun `0x0017 does not run through decode pipeline`() = runTest(UnconfinedTestDispatcher()) {
            val profile = mockProfile {
                every { decodeStemPress(any()) } returns StemPressEvent(
                    StemPressEvent.PressType.SINGLE,
                    StemPressEvent.Bud.LEFT
                )
            }
            val engine = createEngine(profile)
            engine.startReady(this as TestScope)

            val collected = mutableListOf<StemPressEvent>()
            val collector = launch { engine.stemPressEvents.collect { collected.add(it) } }

            val fill = ByteArray(65) { 0xFF.toByte() }
            val descriptor = hexToBytes("00 04 00 00 44 00 01 A1 81") + fill
            engine.processMessage(hidMessage(descriptor))
            runCurrent()

            // If 0x0017 went through the decode pipeline, decodeStemPress would fire
            // and emit a StemPressEvent. The fast-path should bypass all decode calls.
            collected.shouldBeEmpty()
            collector.cancel()
        }
    }

    // ── Heart rate (opcode 0x17 RTBuddy frames) ─────────────

    @Nested
    inner class HeartRateTests {

        private fun rtBuddyMessage(body: ByteArray): AapMessage {
            val payload = byteArrayOf(0x00, 0x00, 0x10, 0x00, (body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body
            val raw = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00) + payload
            return AapMessage(raw = raw, commandType = 0x0017, payload = payload)
        }

        private fun directoryRecord(serviceId: Int, name: String) = Proto.bytesField(
            3,
            Proto.varintField(1, serviceId) + Proto.bytesField(2, name.encodeToByteArray()),
        )

        private fun sampleMessage(serviceId: Int, bpm: Int): AapMessage {
            val sample = ByteArray(18).also {
                it[1] = bpm.toByte()
                it[15] = 0x10
            }
            return rtBuddyMessage(
                Proto.varintField(1, 11) + Proto.varintField(2, 3) +
                        Proto.bytesField(7, Proto.varintField(1, serviceId) + Proto.bytesField(3, sample))
            )
        }

        private fun engineWithService20(scope: TestScope): AapSessionEngine = createEngine().apply {
            startReady(scope)
            processMessage(rtBuddyMessage(directoryRecord(19, "HostLibHID") + directoryRecord(20, "HeartRateService")))
        }

        @Test
        fun `service directory sets the heart-rate service id`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.state.value.heartRateServiceId shouldBe 20
        }

        @Test
        fun `directory naming the current id HostLibHID clears it`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(rtBuddyMessage(directoryRecord(20, "HostLibHID")))
            engine.state.value.heartRateServiceId.shouldBeNull()
        }

        @Test
        fun `directory excluding another id keeps the current one`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(rtBuddyMessage(directoryRecord(19, "HostLibHID")))
            engine.state.value.heartRateServiceId shouldBe 20
        }

        @Test
        fun `live sample sets the heart-rate reading`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(sampleMessage(serviceId = 20, bpm = 74))
            engine.state.value.heartRate shouldBe AapPodState.HeartRateReading(bpm = 74, receivedAt = Instant.ofEpochMilli(1000L))
        }

        @Test
        fun `sample for another service is ignored`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(sampleMessage(serviceId = 19, bpm = 74))
            engine.state.value.heartRate.shouldBeNull()
        }

        @Test
        fun `reset clears service id and reading`() {
            val engine = engineWithService20(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(sampleMessage(serviceId = 20, bpm = 74))
            engine.state.value.heartRateServiceId.shouldNotBeNull()
            engine.state.value.heartRate.shouldNotBeNull()

            engine.reset()

            engine.state.value.heartRateServiceId.shouldBeNull()
            engine.state.value.heartRate.shouldBeNull()
        }
    }

    // ── Cross-thread serialization ──────────────────────────

    @Nested
    inner class ConcurrencyTests {

        /** Its first `now()` on [blockOn]'s thread parks until [release] opens. */
        private inner class ParkingTimeSource {
            val blockOn = AtomicReference<Thread?>()
            val parked = CountDownLatch(1)
            val release = CountDownLatch(1)

            val timeSource = mockk<TimeSource> {
                every { currentTimeMillis() } returns 1000L
                every { elapsedRealtime() } returns 1000L
                every { now() } answers {
                    if (blockOn.compareAndSet(Thread.currentThread(), null)) {
                        parked.countDown()
                        release.await()
                    }
                    Instant.ofEpochMilli(1000L)
                }
            }

            /** Runs [block] once a thread is parked, then always opens [release]. */
            fun <T> whileParked(block: () -> T): T = try {
                parked.await(5, TimeUnit.SECONDS) shouldBe true
                block()
            } finally {
                release.countDown()
            }
        }

        /** Daemon thread whose failure [joinAndRethrow] rethrows. */
        private inner class Worker(block: () -> Unit) {
            private val failure = AtomicReference<Throwable?>()
            val thread: Thread = thread(isDaemon = true) {
                try {
                    block()
                } catch (t: Throwable) {
                    failure.set(t)
                }
            }

            /** True once this waits on the engine's monitor; false if it finished underneath the parked holder. */
            fun awaitBlockedInEngine(): Boolean {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (System.nanoTime() < deadline) {
                    when (thread.state) {
                        Thread.State.TERMINATED -> return false
                        Thread.State.BLOCKED -> {
                            if (thread.stackTrace.firstOrNull()?.className == AapSessionEngine::class.java.name) return true
                        }
                        else -> {}
                    }
                    Thread.sleep(1)
                }
                return false
            }

            fun joinAndRethrow() {
                thread.join(5_000)
                thread.isAlive shouldBe false
                failure.get()?.let { throw it }
            }
        }

        @Test
        fun `send during an inbound update keeps both changes`() {
            val time = ParkingTimeSource()
            var battery: Map<AapPodState.BatteryType, AapPodState.Battery>? = null
            val profile = mockProfile { every { decodeBattery(any()) } answers { battery } }
            val engine = AapSessionEngine(profile, time.timeSource)
            engine.startReady(TestScope(UnconfinedTestDispatcher()))

            battery = mapOf(
                AapPodState.BatteryType.LEFT to AapPodState.Battery(
                    AapPodState.BatteryType.LEFT, 0.5f, AapPodState.ChargingState.NOT_CHARGING,
                ),
            )
            // Parks inside the battery update, between reading the state and writing it back.
            val inbound = Worker {
                time.blockOn.set(Thread.currentThread())
                engine.processMessage(dummyMessage())
            }
            val (sender, serialized) = time.whileParked {
                val sender = Worker {
                    runBlocking { engine.send(AapCommand.SetAncMode(AapSetting.AncMode.Value.ADAPTIVE)) { } }
                }
                sender to sender.awaitBlockedInEngine()
            }
            inbound.joinAndRethrow()
            sender.joinAndRethrow()

            serialized shouldBe true
            engine.state.value.batteryLeft shouldBe 0.5f
            engine.state.value.pendingAncMode shouldBe AapSetting.AncMode.Value.ADAPTIVE
        }

        @Test
        fun `reset during a send stays DISCONNECTED`() {
            val time = ParkingTimeSource()
            val engine = AapSessionEngine(mockProfile(), time.timeSource)
            engine.startReady(TestScope(UnconfinedTestDispatcher()))

            // Parks in the charge-cap optimistic update, after the send read the READY state.
            val sender = Worker {
                time.blockOn.set(Thread.currentThread())
                runBlocking { engine.send(AapCommand.SetDynamicEndOfCharge(true)) { } }
            }
            val (resetter, serialized) = time.whileParked {
                val resetter = Worker { engine.reset() }
                resetter to resetter.awaitBlockedInEngine()
            }
            sender.joinAndRethrow()
            resetter.joinAndRethrow()

            serialized shouldBe true
            engine.state.value.connectionState shouldBe AapPodState.ConnectionState.DISCONNECTED
        }
    }

    @Nested
    inner class MotionTests {

        private var clockMs = 1000L
        private val movingClock = mockk<TimeSource> {
            every { now() } answers { Instant.ofEpochMilli(clockMs) }
            every { currentTimeMillis() } answers { clockMs }
            every { elapsedRealtime() } answers { clockMs }
        }

        private fun rtBuddyMessage(body: ByteArray): AapMessage {
            val payload = byteArrayOf(0x00, 0x00, 0x10, 0x00, (body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body
            val raw = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00) + payload
            return AapMessage(raw = raw, commandType = 0x0017, payload = payload)
        }

        /** Directory metadata entries are `[length] 00 00 09 [ASCII]`. */
        private fun directoryRecord(serviceId: Int, vararg entries: String): ByteArray {
            val metadata = entries.fold(ByteArray(0)) { acc, e ->
                acc + byteArrayOf(e.length.toByte(), 0x00, 0x00, 0x09) + e.encodeToByteArray()
            }
            return Proto.bytesField(5, Proto.varintField(1, serviceId) + Proto.bytesField(2, metadata))
        }

        private fun sampleMessage(serviceId: Int, sequence: Int, horizontal: Int, vertical: Int = 0): AapMessage {
            val payload = ByteArray(58).also {
                it[0] = 0x01
                it[28] = (horizontal and 0xFF).toByte()
                it[29] = (horizontal shr 8).toByte()
                it[30] = (vertical and 0xFF).toByte()
                it[31] = (vertical shr 8).toByte()
            }
            return rtBuddyMessage(
                Proto.varintField(1, sequence) + Proto.varintField(2, 3) +
                    Proto.bytesField(7, Proto.varintField(1, serviceId) + Proto.bytesField(3, payload))
            )
        }

        private fun engineWithMotion16(scope: TestScope): AapSessionEngine =
            AapSessionEngine(mockProfile(), movingClock).apply {
                startReady(scope)
                processMessage(rtBuddyMessage(directoryRecord(16, "AccessoryService", "devmotion6")))
            }

        @Test
        fun `directory sets the motion service id`() {
            engineWithMotion16(TestScope(UnconfinedTestDispatcher())).state.value.motionServiceId shouldBe 16
        }

        @Test
        fun `a directory frame without the motion service keeps the id`() {
            val engine = engineWithMotion16(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(
                rtBuddyMessage(
                    directoryRecord(17, "AccessoryService", "SPL0") + directoryRecord(18, "AccessoryService", "HostLibHID")
                )
            )
            engine.state.value.motionServiceId shouldBe 16
        }

        @Test
        fun `a directory naming the id as something else clears it`() {
            val engine = engineWithMotion16(TestScope(UnconfinedTestDispatcher()))
            engine.processMessage(rtBuddyMessage(directoryRecord(16, "AccessoryService", "HostLibHID")))
            engine.state.value.motionServiceId.shouldBeNull()
        }

        @Test
        fun `samples carry both axes and their arrival time, without a state update per frame`() =
            runTest(UnconfinedTestDispatcher()) {
                val engine = engineWithMotion16(this)
                val received = mutableListOf<ReceivedMotionSample>()
                val states = mutableListOf<AapPodState>()
                val sampleJob = launch { engine.motionSamples.collect { received += it } }
                val stateJob = launch { engine.state.collect { states += it } }
                val statesBefore = states.size

                (1..50).forEach {
                    clockMs += 10
                    engine.processMessage(sampleMessage(16, it, horizontal = it * 10, vertical = -it))
                }

                received.map { it.sample.rate2 } shouldBe (1..50).map { it * 10 }
                received.map { it.sample.rate3 } shouldBe (1..50).map { -it }
                received.map { it.receivedAtMs } shouldBe (1..50).map { 1000L + it * 10 }
                received.map { it.sessionId }.toSet() shouldBe setOf(engine.state.value.sessionId!!)
                // 500 ms of frames: below the one-per-second freshness refresh.
                states.size shouldBe statesBefore
                sampleJob.cancel()
                stateJob.cancel()
            }

        @Test
        fun `motion frames refresh freshness once per second`() {
            val engine = engineWithMotion16(TestScope(UnconfinedTestDispatcher()))
            val directoryAt = engine.state.value.lastMessageAt

            clockMs += 999
            engine.processMessage(sampleMessage(16, 1, horizontal = 10))
            engine.state.value.lastMessageAt shouldBe directoryAt

            clockMs += 1
            engine.processMessage(sampleMessage(16, 2, horizontal = 10))
            engine.state.value.lastMessageAt shouldBe Instant.ofEpochMilli(clockMs)
        }

        @Test
        fun `warm-up frames are dropped without a state update per frame`() = runTest(UnconfinedTestDispatcher()) {
            val engine = engineWithMotion16(this)
            val received = mutableListOf<ReceivedMotionSample>()
            val states = mutableListOf<AapPodState>()
            val sampleJob = launch { engine.motionSamples.collect { received += it } }
            val stateJob = launch { engine.state.collect { states += it } }
            val statesBefore = states.size

            (1..20).forEach {
                clockMs += 10
                engine.processMessage(sampleMessage(16, it, horizontal = 0))
            }

            received shouldBe emptyList()
            states.size shouldBe statesBefore
            sampleJob.cancel()
            stateJob.cancel()
        }

        @Test
        fun `samples for another service are not motion`() = runTest(UnconfinedTestDispatcher()) {
            val engine = engineWithMotion16(this)
            val received = mutableListOf<ReceivedMotionSample>()
            val job = launch { engine.motionSamples.collect { received += it } }
            engine.processMessage(sampleMessage(14, 1, horizontal = 10))
            received shouldBe emptyList()
            job.cancel()
        }

        @Test
        fun `reset clears the motion service id`() {
            val engine = engineWithMotion16(TestScope(UnconfinedTestDispatcher()))
            engine.reset()
            engine.state.value.motionServiceId.shouldBeNull()
        }
    }
}
