package eu.darken.capod.monitor.core

import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.debug.Bugs
import eu.darken.capod.common.debug.autoreport.AutomaticBugReporter
import eu.darken.capod.monitor.core.aap.AapLifecycleManager
import eu.darken.capod.monitor.core.ble.BlePodMonitor
import eu.darken.capod.monitor.core.cache.CachedDeviceState
import eu.darken.capod.monitor.core.cache.DeviceStateCache
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.ble.BlePodSnapshot
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot
import eu.darken.capod.pods.core.apple.ble.devices.ApplePods
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ReactionConfig
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import testhelpers.upgrade.fakeUpgradeRepo
import java.time.Instant

class DeviceMonitorTest : BaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val timeSource: TimeSource = TestTimeSource(wallNow = Instant.parse("2026-04-05T18:00:00Z"))

    private val testAddress: BluetoothAddress = "AA:BB:CC:DD:EE:FF"
    private val testProfile = AppleDeviceProfile(
        label = "Test AirPods",
        model = PodModel.AIRPODS_PRO2_USBC,
        address = testAddress,
    )
    private val noAddressProfile = AppleDeviceProfile(
        label = "No Address",
        model = PodModel.AIRPODS_PRO2_USBC,
        address = null,
    )
    private val keyedProfile = AppleDeviceProfile(
        label = "Keyed AirPods",
        model = PodModel.AIRPODS_PRO2_USBC,
        address = testAddress,
        identityKey = ByteArray(16) { 0x42 },
    )
    private val noKeyProfile = AppleDeviceProfile(
        label = "No Key AirPods",
        model = PodModel.AIRPODS_PRO2_USBC,
        address = "11:22:33:44:55:66",
    )

    private val testCachedState = CachedDeviceState(
        profileId = testProfile.id,
        model = PodModel.AIRPODS_PRO2_USBC,
        address = testAddress,
        lastSeenAt = Instant.parse("2026-04-05T17:52:09.182Z"),
    )

    private val testAapState = AapPodState(
        connectionState = AapPodState.ConnectionState.READY,
        lastMessageAt = Instant.parse("2026-04-05T17:52:47.881Z"),
    )

    private fun mockBlePodWithProfile(profile: DeviceProfile): BlePodSnapshot {
        val bleMeta = object : BlePodSnapshot.Meta {
            override val profile: DeviceProfile? = profile
        }
        return mockk(relaxed = true) {
            every { meta } returns bleMeta
            every { this@mockk.model } returns profile.model
        }
    }

    private fun mockAnonymousBlePod(model: PodModel): BlePodSnapshot {
        val anonymousMeta = object : BlePodSnapshot.Meta {
            override val profile: DeviceProfile? = null
        }
        return mockk(relaxed = true) {
            every { meta } returns anonymousMeta
            every { this@mockk.model } returns model
        }
    }

    private fun mockAppleBlePod(
        profile: DeviceProfile,
        isIRKMatch: Boolean,
        signalQuality: Float = 0.5f,
    ): ApplePods {
        val appleMeta = ApplePods.AppleMeta(
            isIRKMatch = isIRKMatch,
            profile = profile as? AppleDeviceProfile,
        )
        return mockk(relaxed = true) {
            every { meta } returns appleMeta
            every { this@mockk.model } returns profile.model
            every { this@mockk.signalQuality } returns signalQuality
        }
    }

    private fun mockLiveDualBlePodWithProfile(
        profile: DeviceProfile,
        batteryLeft: Float = 0.9f,
        batteryRight: Float = 1.0f,
    ): BlePodSnapshot {
        val bleMeta = object : BlePodSnapshot.Meta {
            override val profile: DeviceProfile? = profile
        }
        return mockk<DualBlePodSnapshot>(relaxed = true) {
            every { meta } returns bleMeta
            every { this@mockk.model } returns profile.model
            every { seenFirstAt } returns Instant.parse("2026-04-05T17:50:00Z")
            every { seenLastAt } returns Instant.parse("2026-04-05T18:00:00Z")
            every { batteryLeftPodPercent } returns batteryLeft
            every { batteryRightPodPercent } returns batteryRight
        }
    }

    private fun createMonitor(
        ble: List<BlePodSnapshot> = emptyList(),
        aap: Map<BluetoothAddress, AapPodState> = emptyMap(),
        cache: Map<String, CachedDeviceState> = emptyMap(),
        profiles: List<DeviceProfile> = emptyList(),
        connected: List<BluetoothAddress> = emptyList(),
        isPro: Boolean = true,
        scope: CoroutineScope,
    ): DeviceMonitor {
        val blePodMonitor: BlePodMonitor = mockk {
            every { devices } returns MutableStateFlow(ble)
        }
        val aapManager: AapConnectionManager = mockk {
            every { allStates } returns MutableStateFlow(aap)
        }
        val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
            every { cachedStates } returns MutableStateFlow(cache)
            // Relaxed mocks return a mocked child for unstubbed nullable returns,
            // so explicitly delegate load() to the test's cache map.
            coEvery { load(any()) } answers { cache[firstArg<String>()] }
        }
        val profilesRepo: DeviceProfilesRepo = mockk {
            every { this@mockk.profiles } returns MutableStateFlow(profiles)
        }
        val aapLifecycleManager: AapLifecycleManager = mockk(relaxed = true)
        val bluetoothManager: BluetoothManager2 = mockk {
            every { connectedDevices } returns MutableStateFlow(
                connected.map { addr -> mockk<BluetoothDevice2>(relaxed = true) { every { address } returns addr } },
            )
        }

        return DeviceMonitor(
            appScope = scope,
            blePodMonitor = blePodMonitor,
            aapManager = aapManager,
            bluetoothManager = bluetoothManager,
            deviceStateCache = deviceStateCache,
            profilesRepo = profilesRepo,
            aapLifecycleManager = aapLifecycleManager,
            timeSource = timeSource,
            upgradeRepo = fakeUpgradeRepo(MutableStateFlow(isPro)),
        )
    }

    @Test
    fun `BLE present and AAP present - live device has AAP attached`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = listOf(mockBlePodWithProfile(testProfile)),
            aap = mapOf(testAddress to testAapState),
            cache = mapOf(testProfile.id to testCachedState),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        val device = devices.single()
        device.profileId shouldBe testProfile.id
        device.isAapConnected shouldBe true
        device.isAapReady shouldBe true
    }

    /**
     * primaryDeviceByTier must follow the worn/connected pod, not profile-list order. Both profiles
     * are live (so [DeviceMonitor.devices] lists them in profile order, first-profile-first), but
     * only the second profile is system-connected. The old order-only selector would pick the first
     * profile; the tier-ranked selector must pick the system-connected second profile.
     * Regression for the persistent notification + case popup showing a stale, out-of-range device.
     */
    @Test
    fun `primaryDeviceByTier prefers system-connected device over earlier-listed profile`() =
        runTest(testDispatcher) {
            val firstProfile = AppleDeviceProfile(
                label = "First (out of range)",
                model = PodModel.AIRPODS_MAX,
                address = "AA:AA:AA:AA:AA:AA",
            )
            val secondProfile = AppleDeviceProfile(
                label = "Second (worn)",
                model = PodModel.AIRPODS_PRO2_USBC,
                address = "BB:BB:BB:BB:BB:BB",
            )
            val monitor = createMonitor(
                ble = listOf(
                    mockLiveDualBlePodWithProfile(firstProfile),
                    mockLiveDualBlePodWithProfile(secondProfile),
                ),
                profiles = listOf(firstProfile, secondProfile),
                connected = listOf(secondProfile.address!!),
                scope = backgroundScope,
            )

            // Sanity: order-only selection would yield the first profile.
            monitor.devices.first().first().profileId shouldBe firstProfile.id

            // Collect the settled emission: connectedDevices starts with an onStart empty list, so
            // the first combined value sees no system-connected device. Read the last value once the
            // real connected set has propagated.
            var primary: PodDevice? = null
            val job = backgroundScope.launch { monitor.primaryDeviceByTier.collect { primary = it } }
            advanceUntilIdle()
            job.cancel()

            // Tier-ranked selection follows the system-connected (worn) profile instead.
            primary?.profileId shouldBe secondProfile.id
        }

    /**
     * Regression test for https://github.com/d4rken-org/capod/issues/483 — settings disappeared
     * when BLE went stale even though the AAP socket was still healthy.
     */
    @Test
    fun `BLE stale and cache present and AAP present - cached-only device still has AAP attached`() =
        runTest(testDispatcher) {
            val monitor = createMonitor(
                ble = emptyList(), // BLE evicted
                aap = mapOf(testAddress to testAapState),
                cache = mapOf(testProfile.id to testCachedState),
                profiles = listOf(testProfile),
                scope = backgroundScope,
            )

            val devices = monitor.devices.first()

            devices.size shouldBe 1
            val device = devices.single()
            device.profileId shouldBe testProfile.id
            device.address shouldBe testAddress
            device.isAapConnected shouldBe true
            device.isAapReady shouldBe true
        }

    @Test
    fun `BLE stale and cache present and AAP absent - cached-only device has AAP null`() =
        runTest(testDispatcher) {
            val monitor = createMonitor(
                ble = emptyList(),
                aap = emptyMap(), // AAP also gone
                cache = mapOf(testProfile.id to testCachedState),
                profiles = listOf(testProfile),
                scope = backgroundScope,
            )

            val devices = monitor.devices.first()

            devices.size shouldBe 1
            val device = devices.single()
            device.profileId shouldBe testProfile.id
            device.isAapConnected shouldBe false
        }

    @Test
    fun `profile without address shows no cached state and never binds to AAP entries`() = runTest(testDispatcher) {
        val cachedForNoAddress = CachedDeviceState(
            profileId = noAddressProfile.id,
            model = PodModel.AIRPODS_PRO2_USBC,
            address = null,
            lastSeenAt = Instant.parse("2026-04-05T17:52:09.182Z"),
        )
        val monitor = createMonitor(
            ble = emptyList(),
            // AAP map contains an entry, but it's for a different address.
            aap = mapOf(testAddress to testAapState),
            cache = mapOf(noAddressProfile.id to cachedForNoAddress),
            profiles = listOf(noAddressProfile),
            scope = backgroundScope,
        )

        monitor.devices.first() shouldBe emptyList()

        val device = monitor.getDeviceForProfile(noAddressProfile.id)!!
        device.cached shouldBe null
        device.isAapConnected shouldBe false
    }

    @Test
    fun `widgets still get the last-known state of a profile with address`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            cache = mapOf(testProfile.id to testCachedState),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        monitor.getDeviceForProfile(testProfile.id)!!.cached shouldBe testCachedState
    }

    @Test
    fun `a nearby match of a profile without address is neither cached nor given old cached state`() =
        runTest(testDispatcher) {
            val cachedForNoAddress = CachedDeviceState(
                profileId = noAddressProfile.id,
                model = PodModel.AIRPODS_PRO2_USBC,
                address = null,
                lastSeenAt = Instant.parse("2026-04-05T17:52:09.182Z"),
            )
            val cacheFlow = MutableStateFlow(mapOf(noAddressProfile.id to cachedForNoAddress))
            val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
                every { cachedStates } returns cacheFlow
            }
            val monitor = DeviceMonitor(
                appScope = backgroundScope,
                blePodMonitor = mockk { every { devices } returns MutableStateFlow(listOf(mockLiveDualBlePodWithProfile(noAddressProfile))) },
                aapManager = mockk { every { allStates } returns MutableStateFlow(emptyMap()) },
                bluetoothManager = mockk { every { connectedDevices } returns MutableStateFlow(emptyList()) },
                deviceStateCache = deviceStateCache,
                profilesRepo = mockk { every { profiles } returns MutableStateFlow(listOf(noAddressProfile)) },
                aapLifecycleManager = mockk(relaxed = true),
                timeSource = timeSource,
                upgradeRepo = fakeUpgradeRepo(),
            )

            var latest: List<PodDevice> = emptyList()
            val collector = backgroundScope.launch { monitor.devices.collect { latest = it } }
            advanceUntilIdle()

            val device = latest.single()
            device.profileId shouldBe noAddressProfile.id
            device.cached shouldBe null
            coVerify(exactly = 0) { deviceStateCache.save(any(), any()) }
            collector.cancel()
        }

    @Test
    fun `a match made before the profile got its paired device is not cached`() = runTest(testDispatcher) {
        val paired = noAddressProfile.copy(address = testAddress)
        val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
            every { cachedStates } returns MutableStateFlow(emptyMap())
        }
        val monitor = DeviceMonitor(
            appScope = backgroundScope,
            // The snapshot still carries the profile as it was when the advertisement was matched.
            blePodMonitor = mockk { every { devices } returns MutableStateFlow(listOf(mockLiveDualBlePodWithProfile(noAddressProfile))) },
            aapManager = mockk { every { allStates } returns MutableStateFlow(emptyMap()) },
            bluetoothManager = mockk { every { connectedDevices } returns MutableStateFlow(emptyList()) },
            deviceStateCache = deviceStateCache,
            profilesRepo = mockk { every { profiles } returns MutableStateFlow(listOf(paired)) },
            aapLifecycleManager = mockk(relaxed = true),
            timeSource = timeSource,
            upgradeRepo = fakeUpgradeRepo(),
        )

        val collector = backgroundScope.launch { monitor.devices.collect { } }
        advanceUntilIdle()

        coVerify(exactly = 0) { deviceStateCache.save(any(), any()) }
        collector.cancel()
    }

    @Test
    fun `a nearby match of a profile with address is cached`() = runTest(testDispatcher) {
        val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
            every { cachedStates } returns MutableStateFlow(emptyMap())
        }
        val monitor = DeviceMonitor(
            appScope = backgroundScope,
            blePodMonitor = mockk { every { devices } returns MutableStateFlow(listOf(mockLiveDualBlePodWithProfile(testProfile))) },
            aapManager = mockk { every { allStates } returns MutableStateFlow(emptyMap()) },
            bluetoothManager = mockk { every { connectedDevices } returns MutableStateFlow(emptyList()) },
            deviceStateCache = deviceStateCache,
            profilesRepo = mockk { every { profiles } returns MutableStateFlow(listOf(testProfile)) },
            aapLifecycleManager = mockk(relaxed = true),
            timeSource = timeSource,
            upgradeRepo = fakeUpgradeRepo(),
        )

        val collector = backgroundScope.launch { monitor.devices.collect { } }
        advanceUntilIdle()

        coVerify(atLeast = 1) { deviceStateCache.save(testProfile.id, any()) }
        collector.cancel()
    }

    /**
     * Cold-start AAP-only synthesis: AAP socket is alive (CONNECTING) but no BLE
     * detection has happened yet and the cache hasn't been written. The merge must
     * still emit a PodDevice for the profile so DeviceSettingsScreen can render.
     */
    @Test
    fun `AAP-only synthesis CONNECTING - no BLE no cache`() = runTest(testDispatcher) {
        val connectingAap = AapPodState(
            connectionState = AapPodState.ConnectionState.CONNECTING,
            lastMessageAt = null,
        )
        val monitor = createMonitor(
            ble = emptyList(),
            aap = mapOf(testAddress to connectingAap),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        val device = devices.single()
        device.profileId shouldBe testProfile.id
        device.address shouldBe testProfile.address
        device.model shouldBe testProfile.model
        device.isAapConnected shouldBe true
        device.isAapReady shouldBe false
    }

    @Test
    fun `AAP-only synthesis READY - no BLE no cache`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = emptyList(),
            aap = mapOf(testAddress to testAapState),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        val device = devices.single()
        device.profileId shouldBe testProfile.id
        device.address shouldBe testProfile.address
        device.model shouldBe testProfile.model
        device.isAapConnected shouldBe true
        device.isAapReady shouldBe true
    }

    @Test
    fun `profile in repo with no BLE no cache no AAP - no device emitted`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = emptyList(),
            aap = emptyMap(),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 0
    }

    @Test
    fun `getDeviceForProfile AAP-only fallback - returns synthesized device`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = emptyList(),
            aap = mapOf(testAddress to testAapState),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val device = monitor.getDeviceForProfile(testProfile.id)

        device shouldNotBe null
        device!!.profileId shouldBe testProfile.id
        device.address shouldBe testProfile.address
        device.model shouldBe testProfile.model
        device.isAapConnected shouldBe true
    }

    @Test
    fun `getDeviceForProfile no BLE no cache no AAP - returns synthesized bare device`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = emptyList(),
            aap = emptyMap(),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val device = monitor.getDeviceForProfile(testProfile.id)

        // Pristine profile must still be reachable so the Reactions section in
        // DeviceSettings can be edited even before the device has ever been observed.
        device shouldNotBe null
        device!!.profileId shouldBe testProfile.id
        device.reactions shouldBe testProfile.reactionConfig
        device.ble shouldBe null
        device.isLive shouldBe false
    }

    @Test
    fun `getDeviceForProfile profile not in repo - returns null`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = emptyList(),
            aap = emptyMap(),
            cache = emptyMap(),
            profiles = emptyList(),
            scope = backgroundScope,
        )

        val device = monitor.getDeviceForProfile("nonexistent-profile-id")

        device shouldBe null
    }

    /**
     * Stale-cache regression: after a model correction
     * (`AapAutoConnect.correctModelOnDeviceInfo`) the profile's model is updated, but the
     * cache still holds the old model from before correction. The PodDevice must reflect
     * the profile (current truth), not the cache (stale snapshot).
     */
    @Test
    fun `stale cache vs updated profile model - profile wins`() = runTest(testDispatcher) {
        val staleCache = CachedDeviceState(
            profileId = testProfile.id,
            model = PodModel.AIRPODS_PRO2,           // old model in cache
            address = testAddress,
            lastSeenAt = Instant.parse("2026-04-05T17:52:09.182Z"),
        )
        // testProfile.model = AIRPODS_PRO2_USBC (the correction)
        val monitor = createMonitor(
            ble = emptyList(),
            aap = emptyMap(),
            cache = mapOf(testProfile.id to staleCache),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        devices.single().model shouldBe PodModel.AIRPODS_PRO2_USBC
    }

    @Test
    fun `stale cache vs updated profile address - profile wins`() = runTest(testDispatcher) {
        val staleCache = CachedDeviceState(
            profileId = testProfile.id,
            model = PodModel.AIRPODS_PRO2_USBC,
            address = "00:00:00:00:00:00",            // old address in cache
            lastSeenAt = Instant.parse("2026-04-05T17:52:09.182Z"),
        )
        // testProfile.address = "AA:BB:CC:DD:EE:FF"
        val monitor = createMonitor(
            ble = emptyList(),
            aap = emptyMap(),
            cache = mapOf(testProfile.id to staleCache),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        devices.single().address shouldBe testAddress
    }

    /**
     * De-dupe: an anonymous BLE pod (no IRK match) of the same model as a synthesized
     * AAP-only profile is most likely the same physical device with broken/missing keys.
     * Hide the anonymous pod to avoid showing two cards.
     */
    @Test
    fun `de-dupe - anonymous BLE pod with matching model is hidden`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = listOf(mockAnonymousBlePod(PodModel.AIRPODS_PRO2_USBC)),
            aap = mapOf(testAddress to testAapState),
            cache = emptyMap(),
            profiles = listOf(testProfile),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 1
        val device = devices.single()
        device.profileId shouldBe testProfile.id
        device.isAapConnected shouldBe true
    }

    @Test
    fun `de-dupe - anonymous BLE pod with different model is kept`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            ble = listOf(mockAnonymousBlePod(PodModel.AIRPODS_PRO)),   // different model
            aap = mapOf(testAddress to testAapState),
            cache = emptyMap(),
            profiles = listOf(testProfile),                              // model = PRO2_USBC
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 2
        // One anonymous BLE pod (no profile), one synthesized AAP-only profile
        devices.count { it.profileId == null } shouldBe 1
        devices.count { it.profileId == testProfile.id } shouldBe 1
    }

    @Test
    fun `profile dedup - two live pods with same IRK-backed profileId collapsed to IRK winner`() =
        runTest(testDispatcher) {
            val irkPod = mockAppleBlePod(keyedProfile, isIRKMatch = true, signalQuality = 0.6f)
            val strangerPod = mockAppleBlePod(keyedProfile, isIRKMatch = false, signalQuality = 0.8f)
            val monitor = createMonitor(
                ble = listOf(irkPod, strangerPod),
                profiles = listOf(keyedProfile),
                scope = backgroundScope,
            )

            val devices = monitor.devices.first()

            devices.size shouldBe 1
            devices.single().ble shouldBe irkPod
        }

    @Test
    fun `profile dedup - two IRK-matched pods for same profile keeps higher signal quality`() =
        runTest(testDispatcher) {
            val weakPod = mockAppleBlePod(keyedProfile, isIRKMatch = true, signalQuality = 0.3f)
            val strongPod = mockAppleBlePod(keyedProfile, isIRKMatch = true, signalQuality = 0.9f)
            val monitor = createMonitor(
                ble = listOf(weakPod, strongPod),
                profiles = listOf(keyedProfile),
                scope = backgroundScope,
            )

            val devices = monitor.devices.first()

            devices.size shouldBe 1
            devices.single().ble shouldBe strongPod
        }

    @Test
    fun `profile dedup - two pods with same no-IRK profileId are NOT collapsed`() =
        runTest(testDispatcher) {
            val pod1 = mockAppleBlePod(noKeyProfile, isIRKMatch = false, signalQuality = 0.6f)
            val pod2 = mockAppleBlePod(noKeyProfile, isIRKMatch = false, signalQuality = 0.8f)
            val monitor = createMonitor(
                ble = listOf(pod1, pod2),
                profiles = listOf(noKeyProfile),
                scope = backgroundScope,
            )

            val devices = monitor.devices.first()

            devices.size shouldBe 2
        }

    @Test
    fun `profile dedup - anonymous pods always pass through`() = runTest(testDispatcher) {
        val anon1 = mockAnonymousBlePod(PodModel.AIRPODS_PRO2_USBC)
        val anon2 = mockAnonymousBlePod(PodModel.AIRPODS_PRO2_USBC)
        val monitor = createMonitor(
            ble = listOf(anon1, anon2),
            profiles = emptyList(),
            scope = backgroundScope,
        )

        val devices = monitor.devices.first()

        devices.size shouldBe 2
    }

    @AfterEach
    fun resetBugsReporter() {
        Bugs.reporter = null
    }

    /**
     * Regression: a NPE in the cache merge path used to throw out of `onEach { persistLiveDevices }`,
     * cancelling the upstream `combine` and freezing every downstream observer (overview, widgets,
     * etc.) for the rest of the process lifetime. The persist loop now catches and reports.
     *
     * Throws from inside `toCachedState` (via a BLE getter) rather than from `save()` so the test
     * locks in that the catch covers the actual NPE boundary, not just the cache I/O boundary.
     */
    @Test
    fun `flow keeps emitting after persist failure and only reports the bug once per profile`() =
        runTest(testDispatcher) {
            val reporter = mockk<AutomaticBugReporter>(relaxed = true)
            Bugs.reporter = reporter

            val bleFlow = MutableStateFlow(listOf(mockThrowingDualBlePodWithProfile(testProfile)))
            val aapFlow = MutableStateFlow(emptyMap<BluetoothAddress, AapPodState>())
            val cacheFlow = MutableStateFlow<Map<String, CachedDeviceState>>(emptyMap())
            val profilesFlow = MutableStateFlow<List<DeviceProfile>>(listOf(testProfile))

            val blePodMonitor: BlePodMonitor = mockk { every { devices } returns bleFlow }
            val aapManager: AapConnectionManager = mockk { every { allStates } returns aapFlow }
            val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
                every { cachedStates } returns cacheFlow
                coEvery { load(any()) } answers { cacheFlow.value[firstArg<String>()] }
            }
            val profilesRepo: DeviceProfilesRepo = mockk { every { profiles } returns profilesFlow }
            val aapLifecycleManager: AapLifecycleManager = mockk(relaxed = true)
            val bluetoothManager: BluetoothManager2 = mockk {
                every { connectedDevices } returns MutableStateFlow(emptyList())
            }

            val monitor = DeviceMonitor(
                appScope = backgroundScope,
                blePodMonitor = blePodMonitor,
                aapManager = aapManager,
                bluetoothManager = bluetoothManager,
                deviceStateCache = deviceStateCache,
                profilesRepo = profilesRepo,
                aapLifecycleManager = aapLifecycleManager,
                timeSource = timeSource,
                upgradeRepo = fakeUpgradeRepo(),
            )

            val received = mutableListOf<List<PodDevice>>()
            val collector = backgroundScope.launch {
                monitor.devices.collect { received += it }
            }
            advanceUntilIdle()
            val initialEmissionCount = received.size
            initialEmissionCount shouldNotBe 0

            // Trigger more emissions; toCachedState keeps throwing inside the persist loop, but
            // the flow must survive instead of cancelling its upstream combine.
            bleFlow.value = listOf(mockThrowingDualBlePodWithProfile(testProfile))
            advanceUntilIdle()
            bleFlow.value = listOf(mockThrowingDualBlePodWithProfile(testProfile))
            advanceUntilIdle()

            // The flow survived: at least two more emissions arrived after the failing merge.
            (received.size - initialEmissionCount) shouldBe 2
            // The cache write must NOT have been attempted — the failure was upstream of save().
            coVerify(exactly = 0) { deviceStateCache.save(any(), any()) }
            // Dedup: even though merge failed on every emission for the same profile, only one report.
            verify(exactly = 1) { reporter.notify(any()) }

            collector.cancel()
        }

    /**
     * A live BLE pod whose battery getter throws on read. Used to simulate the NPE that R8/JIT
     * was producing inside the cache merge path — the throw originates inside `toCachedState`,
     * before `save()` is called.
     */
    private fun mockThrowingDualBlePodWithProfile(profile: DeviceProfile): BlePodSnapshot {
        val bleMeta = object : BlePodSnapshot.Meta {
            override val profile: DeviceProfile? = profile
        }
        return mockk<DualBlePodSnapshot>(relaxed = true) {
            every { meta } returns bleMeta
            every { this@mockk.model } returns profile.model
            every { seenFirstAt } returns Instant.parse("2026-04-05T17:50:00Z")
            every { seenLastAt } returns Instant.parse("2026-04-05T18:00:00Z")
            every { batteryLeftPodPercent } throws NullPointerException("synthetic merge failure")
        }
    }

    @Test
    fun `cache-only refresh does not trigger another persist cycle`() = runTest(testDispatcher) {
        val bleFlow = MutableStateFlow(listOf(mockLiveDualBlePodWithProfile(testProfile)))
        val aapFlow = MutableStateFlow(emptyMap<BluetoothAddress, AapPodState>())
        val cacheFlow = MutableStateFlow<Map<String, CachedDeviceState>>(emptyMap())
        val profilesFlow = MutableStateFlow<List<DeviceProfile>>(listOf(testProfile))

        val blePodMonitor: BlePodMonitor = mockk {
            every { devices } returns bleFlow
        }
        val aapManager: AapConnectionManager = mockk {
            every { allStates } returns aapFlow
        }
        val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
            every { cachedStates } returns cacheFlow
            coEvery { load(any()) } answers { cacheFlow.value[firstArg<String>()] }
            coEvery { save(any(), any()) } answers {
                val profileId = firstArg<String>()
                val state = secondArg<CachedDeviceState>()
                cacheFlow.value += (profileId to state)
                Unit
            }
        }
        val profilesRepo: DeviceProfilesRepo = mockk {
            every { profiles } returns profilesFlow
        }
        val aapLifecycleManager: AapLifecycleManager = mockk(relaxed = true)
        val bluetoothManager: BluetoothManager2 = mockk {
            every { connectedDevices } returns MutableStateFlow(emptyList())
        }

        val monitor = DeviceMonitor(
            appScope = backgroundScope,
            blePodMonitor = blePodMonitor,
            aapManager = aapManager,
            bluetoothManager = bluetoothManager,
            deviceStateCache = deviceStateCache,
            profilesRepo = profilesRepo,
            aapLifecycleManager = aapLifecycleManager,
            timeSource = timeSource,
            upgradeRepo = fakeUpgradeRepo(),
        )

        val collector: Job = backgroundScope.launch {
            monitor.devices.collect { }
        }
        advanceUntilIdle()

        coVerify(exactly = 1) { deviceStateCache.save(testProfile.id, any()) }

        val persisted = cacheFlow.value.getValue(testProfile.id)
        cacheFlow.value += testProfile.id to persisted.copy(
            left = CachedDeviceState.CachedBatterySlot(
                percent = 0.1f,
                updatedAt = persisted.left?.updatedAt ?: Instant.parse("2026-04-05T18:00:00Z"),
            ),
        )
        advanceUntilIdle()

        coVerify(exactly = 1) { deviceStateCache.save(testProfile.id, any()) }
        collector.cancel()
    }

    private val proProfile = testProfile.copy(
        autoPlay = true,
        autoPause = true,
        onePodMode = true,
        showPopUpOnCaseOpen = true,
        notifyWhenCharged = true,
        headGestures = true,
    )

    @Test
    fun `without Pro, devices carry the free reactions but the profile keeps its own`() = runTest(testDispatcher) {
        val monitor = createMonitor(profiles = listOf(proProfile), isPro = false, scope = backgroundScope)

        val device = monitor.getDeviceForProfile(proProfile.id)!!

        device.reactions shouldBe ReactionConfig(onePodMode = true)
    }

    @Test
    fun `with Pro, devices carry the stored reactions`() = runTest(testDispatcher) {
        val monitor = createMonitor(profiles = listOf(proProfile), isPro = true, scope = backgroundScope)

        monitor.getDeviceForProfile(proProfile.id)!!.reactions shouldBe proProfile.reactionConfig
    }

    @Test
    fun `without Pro, the devices flow carries the free reactions`() = runTest(testDispatcher) {
        val monitor = createMonitor(
            profiles = listOf(proProfile),
            cache = mapOf(proProfile.id to testCachedState),
            isPro = false,
            scope = backgroundScope,
        )

        monitor.devices.first().single { it.profileId == proProfile.id }.reactions shouldBe ReactionConfig(onePodMode = true)
    }
}
