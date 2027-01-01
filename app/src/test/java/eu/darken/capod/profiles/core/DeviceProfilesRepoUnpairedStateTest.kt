package eu.darken.capod.profiles.core

import eu.darken.capod.monitor.core.battery.BatteryDrainStore
import eu.darken.capod.monitor.core.cache.CachedDeviceState
import eu.darken.capod.monitor.core.cache.DeviceStateCache
import eu.darken.capod.pods.core.apple.PodModel
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.coroutine.runTest2
import testhelpers.datastore.FakeDataStoreValue
import java.time.Instant

class DeviceProfilesRepoUnpairedStateTest : BaseTest() {

    private val deviceStateCache: DeviceStateCache = mockk(relaxed = true) {
        coEvery { load(any()) } returns null
    }
    private val batteryDrainStore: BatteryDrainStore = mockk(relaxed = true)

    private fun createRepo(
        initialProfiles: List<DeviceProfile>,
        scope: CoroutineScope,
    ): Pair<DeviceProfilesRepo, FakeDataStoreValue<DeviceProfilesContainer>> {
        val fakeProfiles = FakeDataStoreValue(DeviceProfilesContainer(initialProfiles))
        val settings = mockk<DeviceProfilesSettings> {
            every { profiles } returns fakeProfiles.mock
            every { defaultProfileCreated } returns FakeDataStoreValue(true).mock
            every { reactionMigrationDone } returns FakeDataStoreValue(true).mock
            every { hadLegacyReactionData } returns FakeDataStoreValue(false).mock
        }
        val repo = DeviceProfilesRepo(
            scope = scope,
            context = mockk(relaxed = true),
            generalSettings = mockk(relaxed = true),
            settings = settings,
            deviceStateCache = deviceStateCache,
            batteryDrainStore = batteryDrainStore,
            json = Json { ignoreUnknownKeys = true },
        )
        return repo to fakeProfiles
    }

    private val unpaired = AppleDeviceProfile(id = "p", label = "My Headphones", address = null)

    @Test
    fun `selecting the paired device drops state stored without one`() = runTest2 {
        val (repo, fakeProfiles) = createRepo(listOf(unpaired), this)

        repo.updateProfile(unpaired.copy(address = "AA:BB:CC:DD:EE:FF"))

        fakeProfiles.value.profiles.single().address shouldBe "AA:BB:CC:DD:EE:FF"
        coVerify(exactly = 1) { deviceStateCache.delete("p") }
        coVerify(exactly = 1) { batteryDrainStore.delete("p") }
    }

    @Test
    fun `selecting the paired device through the atomic update drops it too`() = runTest2 {
        val (repo, _) = createRepo(listOf(unpaired), this)

        repo.updateAppleProfile("p") { it.copy(address = "AA:BB:CC:DD:EE:FF") }

        coVerify(exactly = 1) { deviceStateCache.delete("p") }
        coVerify(exactly = 1) { batteryDrainStore.delete("p") }
    }

    @Test
    fun `picking the same pods again keeps what was learned from them`() = runTest2 {
        coEvery { deviceStateCache.load("p") } returns CachedDeviceState(
            profileId = "p",
            model = PodModel.AIRPODS_PRO2,
            address = "AA:BB:CC:DD:EE:FF",
            lastSeenAt = Instant.parse("2026-04-05T17:52:09Z"),
        )
        val (repo, _) = createRepo(listOf(unpaired), this)

        repo.updateProfile(unpaired.copy(address = "AA:BB:CC:DD:EE:FF"))

        coVerify(exactly = 0) { deviceStateCache.delete(any()) }
        coVerify(exactly = 0) { batteryDrainStore.delete(any()) }
    }

    @Test
    fun `removing the paired device drops nothing`() = runTest2 {
        val (repo, _) = createRepo(listOf(unpaired.copy(address = "AA:BB:CC:DD:EE:FF")), this)

        repo.updateProfile(unpaired)

        coVerify(exactly = 0) { deviceStateCache.delete(any()) }
        coVerify(exactly = 0) { batteryDrainStore.delete(any()) }
    }

    @Test
    fun `edits that keep the paired device keep its last-known state`() = runTest2 {
        val paired = unpaired.copy(address = "AA:BB:CC:DD:EE:FF")
        val (repo, _) = createRepo(listOf(paired), this)

        repo.updateProfile(paired.copy(label = "Renamed"))
        repo.updateAppleProfile("p") { it.copy(label = "Renamed again") }

        coVerify(exactly = 0) { deviceStateCache.delete(any()) }
        coVerify(exactly = 0) { batteryDrainStore.delete(any()) }
    }

    @Test
    fun `edits that keep the profile without a paired device drop nothing`() = runTest2 {
        val (repo, _) = createRepo(listOf(unpaired), this)

        repo.updateProfile(unpaired.copy(label = "Renamed"))

        coVerify(exactly = 0) { deviceStateCache.delete(any()) }
        coVerify(exactly = 0) { batteryDrainStore.delete(any()) }
    }
}
