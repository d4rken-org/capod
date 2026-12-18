package eu.darken.capod.monitor.core.companion

import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.worker.MonitorControl
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.coroutine.TestDispatcherProvider
import kotlin.time.Duration.Companion.seconds

class CompanionMonitorStarterTest : BaseTest() {

    private val mode = MutableStateFlow(MonitorMode.AUTOMATIC)
    private val profiles = MutableStateFlow<List<DeviceProfile>>(
        listOf(AppleDeviceProfile(label = "Test", address = ADDRESS))
    )
    private val connected = MutableStateFlow<List<BluetoothDevice2>>(emptyList())
    private val aapStates = MutableStateFlow<Map<BluetoothAddress, AapPodState>>(emptyMap())
    private val monitorControl = mockk<MonitorControl>(relaxed = true)

    private fun TestScope.createStarter(
        bluetoothManager: BluetoothManager2 = mockk { every { connectedDevices } returns connected },
    ) = CompanionMonitorStarter(
        appScope = backgroundScope,
        dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher(testScheduler)),
        monitorModeResolver = mockk<MonitorModeResolver> { every { effectiveMode } returns mode },
        profilesRepo = mockk<DeviceProfilesRepo> { every { profiles } returns this@CompanionMonitorStarterTest.profiles },
        bluetoothManager = bluetoothManager,
        aapConnectionManager = mockk<AapConnectionManager> { every { allStates } returns aapStates },
        monitorControl = monitorControl,
    )

    private fun device(address: String): BluetoothDevice2 = mockk { every { this@mockk.address } returns address }

    @Test
    fun `ALWAYS starts the monitor`() = runTest {
        mode.value = MonitorMode.ALWAYS

        createStarter().onCompanionBound()
        runCurrent()

        verify(exactly = 1) { monitorControl.startMonitor(forceStart = false) }
    }

    @Test
    fun `AUTOMATIC starts only with a profile's device connected`() = runTest {
        val starter = createStarter()

        starter.onCompanionBound()
        runCurrent()
        verify(exactly = 0) { monitorControl.startMonitor(any()) }

        connected.value = listOf(device(ADDRESS))
        starter.onCompanionBound()
        runCurrent()
        verify(exactly = 1) { monitorControl.startMonitor(forceStart = false) }
    }

    @Test
    fun `AUTOMATIC starts with an AAP session and nothing connected`() = runTest {
        aapStates.value = mapOf(ADDRESS to mockk<AapPodState>())

        createStarter().onCompanionBound()
        runCurrent()

        verify(exactly = 1) { monitorControl.startMonitor(forceStart = false) }
    }

    @Test
    fun `MANUAL never starts`() = runTest {
        mode.value = MonitorMode.MANUAL
        connected.value = listOf(device(ADDRESS))

        createStarter().onCompanionBound()
        runCurrent()

        verify(exactly = 0) { monitorControl.startMonitor(any()) }
    }

    @Test
    fun `ALWAYS does not depend on the connection state`() = runTest {
        mode.value = MonitorMode.ALWAYS
        val failing = mockk<BluetoothManager2> {
            every { connectedDevices } returns flow { throw SecurityException("no BLUETOOTH_CONNECT") }
        }

        createStarter(failing).onCompanionBound()
        runCurrent()

        verify(exactly = 1) { monitorControl.startMonitor(forceStart = false) }
    }

    @Test
    fun `an unreadable connection state starts nothing in AUTOMATIC`() = runTest {
        val failing = mockk<BluetoothManager2> {
            every { connectedDevices } returns flow { throw SecurityException("no BLUETOOTH_CONNECT") }
        }

        createStarter(failing).onCompanionBound()
        runCurrent()

        verify(exactly = 0) { monitorControl.startMonitor(any()) }
    }

    @Test
    fun `a connection state that never arrives starts nothing in AUTOMATIC`() = runTest {
        val silent = mockk<BluetoothManager2> {
            every { connectedDevices } returns flow<List<BluetoothDevice2>> { awaitCancellation() }
        }

        createStarter(silent).onCompanionBound()
        advanceTimeBy(11.seconds)
        runCurrent()

        verify(exactly = 0) { monitorControl.startMonitor(any()) }
    }

    companion object {
        private const val ADDRESS = "CC:22:FE:25:69:63"
    }
}
