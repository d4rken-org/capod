package eu.darken.capod.common.upgrade

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import java.time.Instant

class UpgradeRepoExtensionsTest : BaseTest() {

    private class FakeInfo(
        override val isPro: Boolean,
        override val isSettled: Boolean,
        override val error: Throwable? = null,
    ) : UpgradeRepo.Info {
        override val type: UpgradeRepo.Type = UpgradeRepo.Type.FOSS
        override val upgradedAt: Instant? = null
    }

    private class FakeRepo(
        pro: Boolean,
        settled: Boolean,
        error: Throwable? = null,
    ) : UpgradeRepo {
        // Settledness rides the Info itself — a single flow, like the production repos.
        val infoFlow = MutableStateFlow<UpgradeRepo.Info>(FakeInfo(pro, settled, error))

        override val storeSite: String = ""
        override val upgradeSite: String = ""
        override val betaSite: String = ""
        override val upgradeInfo: Flow<UpgradeRepo.Info> = infoFlow
        override suspend fun refresh() = Unit

        fun settle(pro: Boolean, error: Throwable? = null) {
            infoFlow.value = FakeInfo(pro, isSettled = true, error = error)
        }
    }

    // region isProForUi (UI gate)

    @Test
    fun `pro user resolves true without waiting`() = runTest {
        FakeRepo(pro = true, settled = true).isProForUi() shouldBe true
        currentTime shouldBe 0
    }

    @Test
    fun `confirmed non-pro resolves false without waiting`() = runTest {
        FakeRepo(pro = false, settled = true).isProForUi() shouldBe false
        currentTime shouldBe 0
    }

    @Test
    fun `unknown status gets the benefit of the doubt without waiting`() = runTest {
        // GPlay cold start: upgradeInfo reports non-Pro until the first billing result. A paying
        // user's tap must not be bounced to the upgrade screen or held up by that race.
        FakeRepo(pro = false, settled = false).isProForUi() shouldBe true
        FakeRepo(pro = false, settled = true, error = IllegalStateException("billing")).isProForUi() shouldBe true
        currentTime shouldBe 0
    }

    @Test
    fun `cancellation propagates instead of failing open`() = runTest {
        // A destroyed caller (ViewModel gone mid-read) must not continue down the Pro path.
        val repo = object : UpgradeRepo {
            override val storeSite: String = ""
            override val upgradeSite: String = ""
            override val betaSite: String = ""
            override val upgradeInfo: Flow<UpgradeRepo.Info> = flow { awaitCancellation() }
            override suspend fun refresh() = Unit
        }

        val gate = async { repo.isProForUi() }
        runCurrent()
        gate.cancel()

        shouldThrow<CancellationException> { gate.await() }
    }

    @Test
    fun `errors fail open`() = runTest {
        val repo = object : UpgradeRepo {
            override val storeSite: String = ""
            override val upgradeSite: String = ""
            override val betaSite: String = ""
            override val upgradeInfo: Flow<UpgradeRepo.Info> get() = throw IllegalStateException("billing exploded")
            override suspend fun refresh() = Unit
        }
        repo.isProForUi() shouldBe true
    }

    // endregion

    // region proFeaturesEnabled (runtime gate)

    @Test
    fun `proFeaturesEnabled follows settled ownership`() = runTest {
        FakeRepo(pro = true, settled = true).proFeaturesEnabled.first() shouldBe true
        FakeRepo(pro = false, settled = true).proFeaturesEnabled.first() shouldBe false
    }

    @Test
    fun `proFeaturesEnabled fails open while billing is connecting or reports an error`() = runTest {
        FakeRepo(pro = false, settled = false).proFeaturesEnabled.first() shouldBe true
        FakeRepo(pro = false, settled = true, error = IllegalStateException("billing")).proFeaturesEnabled.first() shouldBe true
    }

    @Test
    fun `a settled non-pro the store never answered gets the benefit of the doubt`() = runTest {
        // Google Play unreachable: billing settles on the cached seed without a store answer.
        class StoreInfo(override val isAnsweredByStore: Boolean) : UpgradeRepo.Info, UpgradeRepo.StoreAnswer {
            override val type = UpgradeRepo.Type.GPLAY
            override val isPro = false
            override val isSettled = true
            override val upgradedAt: Instant? = null
            override val error: Throwable? = null
        }

        StoreInfo(isAnsweredByStore = false).proFeaturesEnabled shouldBe true
        StoreInfo(isAnsweredByStore = true).proFeaturesEnabled shouldBe false
    }

    @Test
    fun `proFeaturesEnabled turns off once billing settles without a purchase`() = runTest {
        val repo = FakeRepo(pro = false, settled = false)
        val seen = mutableListOf<Boolean>()
        val job = launch { repo.proFeaturesEnabled.collect { seen += it } }
        runCurrent()

        repo.settle(pro = false)
        runCurrent()

        seen shouldBe listOf(true, false)
        job.cancel()
    }

    // endregion
}
