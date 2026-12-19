package eu.darken.capod.common.upgrade.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.common.datastore.createValue
import eu.darken.capod.common.serialization.SerializationCapod
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

// Retained legacy migration: installs that predate the DataStore move still carry their upgrade
// state in the "settings_foss" SharedPreferences file.
private val Context.fossCacheDataStore by preferencesDataStore(
    name = "settings_foss",
    produceMigrations = { ctx -> listOf(SharedPreferencesMigration(ctx, "settings_foss")) },
)

@Singleton
class FossCache internal constructor(
    // Test seam: the store is handed in so a test can supply its own DataStore instead of the
    // Context-bound production delegate. Same pattern as BillingCache.
    private val dataStore: DataStore<Preferences>,
    json: Json,
) {

    @Inject constructor(
        @ApplicationContext context: Context,
        @SerializationCapod json: Json,
    ) : this(context.fossCacheDataStore, json)

    val upgrade = dataStore.createValue<FossUpgrade?>(
        key = UPGRADE_KEY,
        defaultValue = null,
        json = json,
        onErrorFallbackToDefault = true,
    )

    // The same record for the entitlement read: a record that fails to decode throws instead of reading as
    // absent, so the read failure can fall back to whether a record exists at all.
    val upgradeStrict = dataStore.createValue<FossUpgrade?>(
        key = UPGRADE_KEY,
        defaultValue = null,
        json = json,
        onErrorFallbackToDefault = false,
    )

    /** Whether an unlock record is stored at all, even one that no longer decodes. */
    suspend fun hasUpgradeRecord(): Boolean = dataStore.data.first().asMap().keys.any { it.name == UPGRADE_KEY }

    companion object {
        private const val UPGRADE_KEY = "foss.upgrade"
    }

}
