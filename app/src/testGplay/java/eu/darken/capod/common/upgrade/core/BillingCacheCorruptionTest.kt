package eu.darken.capod.common.upgrade.core

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import eu.darken.capod.common.datastore.value
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import testhelpers.BaseTest
import java.io.File

class BillingCacheCorruptionTest : BaseTest() {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `an unreadable cache file is replaced with an empty one carrying the recovery marker`() = runTest {
        // Real time on purpose: BillingCache bounds its reads by cacheTimeoutMs on real dispatchers.
        withContext(Dispatchers.IO) {
            val file = File(tempDir, "settings_gplay.preferences_pb").apply {
                writeBytes(byteArrayOf(-1, -1, -1, -1, -1) + " not a proto".toByteArray())
            }

            // Own DataStore over a temp file: the production delegate is a process singleton.
            val firstJob = Job()
            val cache = BillingCache(
                PreferenceDataStoreFactory.create(
                    corruptionHandler = BillingCache.corruptionHandler { 1_234L },
                    scope = CoroutineScope(Dispatchers.IO + firstJob),
                    produceFile = { file },
                )
            )

            cache.lastProStateAt.value() shouldBe 0L
            cache.lastProStateSku.value() shouldBe ""
            cache.snapshot() shouldBe BillingCache.Snapshot(
                lastProStateAt = 0L,
                lastProStateSku = "",
                proUnconfirmedSince = 0L,
                recoveredAt = 1_234L,
            )

            cache.stampLastProState(OurSku.Iap.PRO_UPGRADE.id, 5_000L)
            cache.lastProStateAt.value() shouldBe 5_000L
            cache.lastProStateSku.value() shouldBe OurSku.Iap.PRO_UPGRADE.id

            firstJob.cancelAndJoin()

            // No corruption handler: the replaced file has to be valid on its own.
            val reopened = BillingCache(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(Dispatchers.IO + Job()),
                    produceFile = { file },
                )
            )
            reopened.snapshot() shouldBe BillingCache.Snapshot(
                lastProStateAt = 5_000L,
                lastProStateSku = OurSku.Iap.PRO_UPGRADE.id,
                proUnconfirmedSince = 0L,
                recoveredAt = 1_234L,
            )
        }
    }
}
