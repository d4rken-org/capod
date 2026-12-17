package eu.darken.capod.monitor.core.companion

import android.annotation.SuppressLint
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import eu.darken.capod.common.hasApiLevel
import javax.inject.Inject
import javax.inject.Singleton

interface CompanionDeviceGateway {

    val isSupported: Boolean

    fun associations(): List<CompanionAssociation>

    fun startObserving(associationId: Int)

    fun stopObserving(associationId: Int)

    fun disassociate(associationId: Int)

    fun associate(address: String, callback: Callback)

    interface Callback {
        fun onPending(intentSender: IntentSender)
        fun onCreated(associationId: Int)
        fun onFailure(cancelled: Boolean, reason: String?)
    }
}

data class CompanionAssociation(
    val id: Int,
    val address: String?,
)

@Singleton
class AndroidCompanionDeviceGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : CompanionDeviceGateway {

    override val isSupported: Boolean = hasApiLevel(37) &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    private val cdm: CompanionDeviceManager by lazy {
        context.getSystemService(CompanionDeviceManager::class.java)
    }

    @SuppressLint("NewApi")
    override fun associations(): List<CompanionAssociation> = cdm.myAssociations.map { it.toAssociation() }

    @SuppressLint("NewApi")
    override fun startObserving(associationId: Int) {
        cdm.startObservingDevicePresence(presenceRequest(associationId))
    }

    @SuppressLint("NewApi")
    override fun stopObserving(associationId: Int) {
        cdm.stopObservingDevicePresence(presenceRequest(associationId))
    }

    @SuppressLint("NewApi")
    override fun disassociate(associationId: Int) {
        cdm.disassociate(associationId)
    }

    @SuppressLint("NewApi")
    override fun associate(address: String, callback: CompanionDeviceGateway.Callback) {
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .setSingleDevice(true)
            .build()
        cdm.associate(request, context.mainExecutor, object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = callback.onPending(intentSender)
            override fun onAssociationCreated(associationInfo: AssociationInfo) = callback.onCreated(associationInfo.id)
            override fun onFailure(errorCode: Int, error: CharSequence?) = callback.onFailure(
                cancelled = errorCode == CompanionDeviceManager.RESULT_USER_REJECTED ||
                        errorCode == CompanionDeviceManager.RESULT_CANCELED,
                reason = error?.toString(),
            )

            override fun onFailure(error: CharSequence?) = callback.onFailure(cancelled = false, reason = error?.toString())
        })
    }

    @SuppressLint("NewApi")
    private fun presenceRequest(associationId: Int) = ObservingDevicePresenceRequest.Builder()
        .setAssociationId(associationId)
        .build()

    @SuppressLint("NewApi")
    private fun AssociationInfo.toAssociation() = CompanionAssociation(
        id = id,
        address = deviceMacAddress?.toString(),
    )
}

@InstallIn(SingletonComponent::class)
@Module
abstract class CompanionModule {

    @Binds
    abstract fun companionDeviceGateway(gateway: AndroidCompanionDeviceGateway): CompanionDeviceGateway
}
