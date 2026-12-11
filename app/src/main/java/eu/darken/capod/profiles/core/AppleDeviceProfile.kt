package eu.darken.capod.profiles.core

import eu.darken.capod.common.serialization.ByteArrayBase64Serializer
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.protocol.IdentityResolvingKey
import eu.darken.capod.pods.core.apple.ble.protocol.ProximityEncryptionKey
import eu.darken.capod.reaction.core.autoconnect.AutoConnectCondition
import eu.darken.capod.reaction.core.charged.ChargedSlotScope
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Parcelize
@Serializable
@SerialName("apple")
data class AppleDeviceProfile(
    @SerialName("id") override val id: ProfileId = UUID.randomUUID().toString(),
    @SerialName("label") override val label: String,
    @SerialName("priority") override val priority: Int = 0,
    @SerialName("model") override val model: PodModel = PodModel.UNKNOWN,
    @SerialName("minimumSignalQuality") override val minimumSignalQuality: Float = DeviceProfile.DEFAULT_MINIMUM_SIGNAL_QUALITY,
    @SerialName("identityKey") @Serializable(with = ByteArrayBase64Serializer::class) val identityKey: IdentityResolvingKey? = null,
    @SerialName("encryptionKey") @Serializable(with = ByteArrayBase64Serializer::class) val encryptionKey: ProximityEncryptionKey? = null,
    @SerialName("address") override val address: String? = null,
    @SerialName("reactionAutoPause") val autoPause: Boolean = false,
    @SerialName("reactionAutoPlay") val autoPlay: Boolean = false,
    @SerialName("reactionStartMusicOnWear") val startMusicOnWear: Boolean = false,
    @SerialName("reactionOnePodMode") val onePodMode: Boolean = false,
    @SerialName("reactionAutoConnect") val autoConnect: Boolean = false,
    @SerialName("reactionAutoConnectCondition") val autoConnectCondition: AutoConnectCondition = AutoConnectCondition.WHEN_SEEN,
    @SerialName("reactionShowPopUpOnCaseOpen") val showPopUpOnCaseOpen: Boolean = false,
    @SerialName("reactionShowPopUpOnConnection") val showPopUpOnConnection: Boolean = false,
    @SerialName("reactionConversationAction") val conversationAction: ConversationAction = ConversationAction.NOTHING,
    @SerialName("reactionConversationVolumeReduction") val conversationVolumeReduction: Int = ReactionConfig.DEFAULT_CONVERSATION_VOLUME_REDUCTION,
    @SerialName("reactionNotifyWhenCharged") val notifyWhenCharged: Boolean = false,
    @SerialName("reactionChargedThreshold") val chargedThreshold: Int = ReactionConfig.DEFAULT_CHARGED_THRESHOLD,
    @SerialName("reactionChargedSlotScope") val chargedSlotScope: ChargedSlotScope = ChargedSlotScope.PODS_AND_CASE,
    @SerialName("reactionNotifyWhenCaseLow") val notifyWhenCaseLow: Boolean = false,
    @SerialName("reactionCaseLowThreshold") val caseLowThreshold: Int = ReactionConfig.DEFAULT_CASE_LOW_THRESHOLD,
    @SerialName("reactionHeadGestures") val headGestures: Boolean = false,
    /** Whether the dashboard battery time-remaining estimate is shown for this device. */
    @SerialName("batteryEstimateEnabled") val batteryEstimateEnabled: Boolean = true,
    /**
     * Last-known device-side AllowOffOption (AAP setting 0x34). Persisted so the UI can honor
     * the learned value across sessions — AAP state is dropped on disconnect, but whether OFF
     * mode is allowed on the device is effectively sticky until the owner toggles it.
     */
    @SerialName("learnedAllowOffEnabled") val learnedAllowOffEnabled: Boolean? = null,
    /**
     * Last-known device-side ListeningModeCycle mask (AAP setting 0x1A). The device never
     * echoes this back as a push setting, so without persistence every reconnect resets the
     * UI to the default 0x0E (no OFF bit) even if the real cycle on-device includes OFF.
     */
    @SerialName("learnedListeningModeCycleMask") val lastRequestedListeningModeCycleMask: Int? = null,
    /**
     * Last-known device-side AdaptiveAudioNoise level (AAP setting 0x2E). Push-only like the
     * other learned settings above, so without persistence every reconnect resets the UI to
     * whatever the device happens to push instead of the user's last chosen level.
     */
    @SerialName("learnedAdaptiveAudioNoiseLevel") val learnedAdaptiveAudioNoiseLevel: Int? = null,
    @SerialName("stemActions") val stemActions: StemActionsConfig = StemActionsConfig(),
) : DeviceProfile, HasReactionConfig {

    override val reactionConfig: ReactionConfig
        get() = ReactionConfig(
            autoPause = autoPause,
            autoPlay = autoPlay,
            startMusicOnWear = startMusicOnWear,
            onePodMode = onePodMode,
            autoConnect = autoConnect,
            autoConnectCondition = autoConnectCondition,
            showPopUpOnCaseOpen = showPopUpOnCaseOpen,
            showPopUpOnConnection = showPopUpOnConnection,
            conversationAction = conversationAction,
            conversationVolumeReduction = conversationVolumeReduction,
            notifyWhenCharged = notifyWhenCharged,
            chargedThreshold = chargedThreshold,
            chargedSlotScope = chargedSlotScope,
            notifyWhenCaseLow = notifyWhenCaseLow,
            caseLowThreshold = caseLowThreshold,
            headGestures = headGestures,
        )

    override fun toString(): String = "AppleDeviceProfile(" +
        "id=$id, label=$label, priority=$priority, model=$model, " +
        "minimumSignalQuality=$minimumSignalQuality, " +
        "identityKey=${if (identityKey == null) "null" else "<redacted>"}, " +
        "encryptionKey=${if (encryptionKey == null) "null" else "<redacted>"}, " +
        "address=$address, autoPause=$autoPause, autoPlay=$autoPlay, " +
        "startMusicOnWear=$startMusicOnWear, " +
        "onePodMode=$onePodMode, autoConnect=$autoConnect, " +
        "autoConnectCondition=$autoConnectCondition, " +
        "showPopUpOnCaseOpen=$showPopUpOnCaseOpen, " +
        "showPopUpOnConnection=$showPopUpOnConnection, " +
        "conversationAction=$conversationAction, " +
        "conversationVolumeReduction=$conversationVolumeReduction, " +
        "notifyWhenCharged=$notifyWhenCharged, " +
        "chargedThreshold=$chargedThreshold, " +
        "chargedSlotScope=$chargedSlotScope, " +
        "notifyWhenCaseLow=$notifyWhenCaseLow, " +
        "caseLowThreshold=$caseLowThreshold, " +
        "headGestures=$headGestures, " +
        "batteryEstimateEnabled=$batteryEstimateEnabled, " +
        "learnedAllowOffEnabled=$learnedAllowOffEnabled, " +
        "lastRequestedListeningModeCycleMask=$lastRequestedListeningModeCycleMask, " +
        "learnedAdaptiveAudioNoiseLevel=$learnedAdaptiveAudioNoiseLevel, " +
        "stemActions=$stemActions" +
        ")"
}