package eu.darken.capod.monitor.core.aap

import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.fromHex
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.KeyExchangeResult
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

/**
 * The key fields on [AppleDeviceProfile] are ByteArrays, so a wrong null-handling or
 * reference-comparison here either writes the profile on every connect or stops persisting keys
 * entirely.
 */
class AapKeyPersisterTest : BaseTest() {

    private val address: BluetoothAddress = "AA:BB:CC:DD:EE:FF"
    private val irkHex = "79-04-65-1E-E2-CC-D9-26-F2-6E-20-EE-3E-CC-DE-79"
    private val encHex = "11-22-33-44-55-66-77-88-99-AA-BB-CC-DD-EE-FF-00"

    private val aapManager = mockk<AapConnectionManager>()
    private val profilesRepo = mockk<DeviceProfilesRepo>()

    private suspend fun runPersister(profile: AppleDeviceProfile, keys: KeyExchangeResult) {
        val keysReceived = MutableSharedFlow<Pair<BluetoothAddress, KeyExchangeResult>>(replay = 1)
        keysReceived.tryEmit(address to keys)

        every { aapManager.keysReceived } returns keysReceived
        every { profilesRepo.profiles } returns flowOf(listOf(profile))
        coEvery { profilesRepo.updateAppleProfile(any(), any()) } returns Unit

        AapKeyPersister(aapManager, profilesRepo).monitor().first()
    }

    private fun profile(
        identityKey: ByteArray? = null,
        encryptionKey: ByteArray? = null,
    ) = AppleDeviceProfile(
        label = "Mine",
        model = PodModel.AIRPODS_PRO2_USBC,
        identityKey = identityKey,
        encryptionKey = encryptionKey,
        address = address,
    )

    /** The profile as the repository would store it: the persister's transform applied to [stored]. */
    private fun capturedProfile(stored: AppleDeviceProfile): AppleDeviceProfile {
        val transform = slot<(AppleDeviceProfile) -> AppleDeviceProfile>()
        coVerify(exactly = 1) { profilesRepo.updateAppleProfile(stored.id, capture(transform)) }
        return transform.captured(stored)
    }

    @Test
    fun `a first key is persisted`() = runTest {
        val read = profile()
        runPersister(profile = read, keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = null))

        capturedProfile(read).identityKey.contentEquals(irkHex.fromHex()) shouldBe true
    }

    @Test
    fun `a key equal by content is not persisted again`() = runTest {
        runPersister(
            profile = profile(identityKey = irkHex.fromHex(), encryptionKey = encHex.fromHex()),
            keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = encHex.fromHex()),
        )

        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `a missing incoming key leaves the stored one alone`() = runTest {
        runPersister(
            profile = profile(identityKey = irkHex.fromHex(), encryptionKey = encHex.fromHex()),
            keys = KeyExchangeResult(irk = null, encKey = encHex.fromHex()),
        )

        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `a changed encryption key is persisted without touching the identity key`() = runTest {
        val newEnc = "00-11-22-33-44-55-66-77-88-99-AA-BB-CC-DD-EE-FF".fromHex()
        val read = profile(identityKey = irkHex.fromHex(), encryptionKey = encHex.fromHex())
        runPersister(profile = read, keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = newEnc))

        val written = capturedProfile(read)
        written.encryptionKey.contentEquals(newEnc) shouldBe true
        written.identityKey.contentEquals(irkHex.fromHex()) shouldBe true
    }

    @Test
    fun `keys land on the stored profile, keeping what changed there after the read`() = runTest {
        val read = profile()
        runPersister(profile = read, keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = null))

        val changedMeanwhile = read.copy(model = PodModel.AIRPODS_PRO3, encryptionKey = encHex.fromHex())
        val written = capturedProfile(changedMeanwhile)
        written.model shouldBe PodModel.AIRPODS_PRO3
        written.identityKey.contentEquals(irkHex.fromHex()) shouldBe true
        written.encryptionKey.contentEquals(encHex.fromHex()) shouldBe true
    }

    @Test
    fun `a key unchanged at the read isn't written back over one stored since`() = runTest {
        val newEnc = "00-11-22-33-44-55-66-77-88-99-AA-BB-CC-DD-EE-FF".fromHex()
        val replacedIrk = "AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA-AA".fromHex()
        val read = profile(identityKey = irkHex.fromHex(), encryptionKey = encHex.fromHex())
        runPersister(profile = read, keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = newEnc))

        val written = capturedProfile(read.copy(identityKey = replacedIrk))
        written.identityKey.contentEquals(replacedIrk) shouldBe true
        written.encryptionKey.contentEquals(newEnc) shouldBe true
    }

    @Test
    fun `keys are not written onto a profile that now points at another device`() = runTest {
        val read = profile()
        runPersister(profile = read, keys = KeyExchangeResult(irk = irkHex.fromHex(), encKey = null))

        val repointed = read.copy(address = "11:22:33:44:55:66")
        capturedProfile(repointed).identityKey shouldBe null
    }
}
