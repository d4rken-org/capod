package eu.darken.capod.reaction.core.autoconnect

import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.NudgeAttemptResult
import eu.darken.capod.common.bluetooth.NudgeAvailability
import eu.darken.capod.common.bluetooth.NudgeCapabilityStore
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.BlePodSnapshot
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.ReactionConfig
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import java.time.Duration

class AutoConnectTest : BaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var bluetoothManager: BluetoothManager2
    private lateinit var deviceMonitor: DeviceMonitor
    private lateinit var nudgeCapabilityStore: NudgeCapabilityStore
    private lateinit var timeSource: TestTimeSource

    private lateinit var devicesFlow: MutableStateFlow<List<PodDevice>>
    private lateinit var connectedDevicesFlow: MutableStateFlow<List<BluetoothDevice2>>

    private val testAddress = "AA:BB:CC:DD:EE:FF"
    private val testBondedDevice: BluetoothDevice2 = mockk(relaxed = true) {
        every { address } returns testAddress
    }
    private val bleSnapshot: BlePodSnapshot = mockk(relaxed = true) {
        every { model } returns PodModel.AIRPODS_PRO3
        every { rawDataHex } returns listOf("76: 07 19 01 24 20")
        every { meta } returns object : BlePodSnapshot.Meta {
            override val profile: DeviceProfile? = null
        }
    }

    @BeforeEach
    fun setup() {
        devicesFlow = MutableStateFlow(emptyList())
        connectedDevicesFlow = MutableStateFlow(emptyList())
        timeSource = TestTimeSource()

        bluetoothManager = mockk {
            every { bondedDevices() } returns flowOf(setOf(testBondedDevice))
            every { connectedDevices } returns connectedDevicesFlow
            coEvery { nudgeConnection(any()) } returns NudgeAttemptResult.Accepted
        }
        deviceMonitor = mockk {
            every { devices } returns devicesFlow
        }
        nudgeCapabilityStore = mockk(relaxed = true) {
            every { availability } returns MutableStateFlow(NudgeAvailability.AVAILABLE)
        }
    }

    private fun createAutoConnect() = AutoConnect(
        bluetoothManager = bluetoothManager,
        deviceMonitor = deviceMonitor,
        nudgeCapabilityStore = nudgeCapabilityStore,
        timeSource = timeSource,
    )

    private fun podDevice(
        ble: BlePodSnapshot?,
        condition: AutoConnectCondition = AutoConnectCondition.WHEN_SEEN,
    ) = PodDevice(
        profileId = "profile",
        ble = ble,
        aap = null,
        profileAddress = testAddress,
        reactions = ReactionConfig(
            autoConnect = true,
            autoConnectCondition = condition,
        ),
    )

    @Test
    fun `no nudge after the phone lost the connection while the device stayed in sight`() = runTest(testDispatcher) {
        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()

        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        job.cancel()
    }

    @Test
    fun `nudges once the device was out of sight and is seen again`() = runTest(testDispatcher) {
        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        devicesFlow.value = listOf(podDevice(ble = null))
        advanceUntilIdle()
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        advanceUntilIdle()
        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(testBondedDevice) }

        job.cancel()
    }

    @Test
    fun `no nudge when the device is first seen shortly after a disconnect out of sight`() = runTest(testDispatcher) {
        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = null))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()

        timeSource.advanceBy(Duration.ofSeconds(29))
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        advanceUntilIdle()

        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        job.cancel()
    }

    @Test
    fun `nudges when the device is first seen long after a disconnect out of sight`() = runTest(testDispatcher) {
        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = null))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()

        timeSource.advanceBy(Duration.ofSeconds(31))
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        advanceUntilIdle()

        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(testBondedDevice) }

        job.cancel()
    }

    @Test
    fun `nudges when seen again after Bluetooth was off during a hold`() = runTest(testDispatcher) {
        val bondedDevicesFlow = MutableStateFlow(setOf(testBondedDevice))
        every { bluetoothManager.bondedDevices() } returns bondedDevicesFlow

        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        bondedDevicesFlow.value = emptySet()
        devicesFlow.value = listOf(podDevice(ble = null))
        advanceUntilIdle()

        bondedDevicesFlow.value = setOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        advanceUntilIdle()

        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(testBondedDevice) }

        job.cancel()
    }

    @Test
    fun `permissive fallback waits out the grace after a disconnect out of sight`() = runTest(testDispatcher) {
        val otherDevice: BluetoothDevice2 = mockk(relaxed = true) {
            every { address } returns "11:22:33:44:55:66"
        }
        connectedDevicesFlow.value = listOf(testBondedDevice)
        devicesFlow.value = listOf(podDevice(ble = null, condition = AutoConnectCondition.CASE_OPEN))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        connectedDevicesFlow.value = emptyList()
        advanceUntilIdle()
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }

        timeSource.advanceBy(Duration.ofSeconds(31))
        connectedDevicesFlow.value = listOf(otherDevice)
        advanceUntilIdle()

        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(testBondedDevice) }

        job.cancel()
    }

    @Test
    fun `nudges on first sight without an observed connection`() = runTest(testDispatcher) {
        devicesFlow.value = listOf(podDevice(ble = bleSnapshot))
        val job = launch { createAutoConnect().monitor().toList() }
        advanceUntilIdle()

        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(testBondedDevice) }

        job.cancel()
    }
}
