package eu.darken.capod.profiles.ui.creation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.navigation.NavigationEntry
import javax.inject.Inject

class DeviceProfileCreationNavigation @Inject constructor() : NavigationEntry {
    override fun EntryProviderScope<NavKey>.setup() {
        entry<Nav.Main.DeviceProfileCreation> { key ->
            DeviceProfileCreationScreenHost(
                profileId = key.profileId,
                openPairedDevicePicker = key.openPairedDevicePicker,
            )
        }
    }

    @Module
    @InstallIn(SingletonComponent::class)
    abstract class Mod {
        @Binds
        @IntoSet
        abstract fun bind(entry: DeviceProfileCreationNavigation): NavigationEntry
    }
}
