package testhelpers.upgrade

import eu.darken.capod.common.upgrade.UpgradeRepo
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** An [UpgradeRepo] with settled billing whose Pro state follows [proState]. */
fun fakeUpgradeRepo(proState: MutableStateFlow<Boolean> = MutableStateFlow(true)): UpgradeRepo = mockk(relaxed = true) {
    every { upgradeInfo } returns proState.map { pro ->
        mockk<UpgradeRepo.Info>(relaxed = true) {
            every { isPro } returns pro
            every { isSettled } returns true
            every { error } returns null
        }
    }
}
