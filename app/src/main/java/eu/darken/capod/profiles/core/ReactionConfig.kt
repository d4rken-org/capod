package eu.darken.capod.profiles.core

import eu.darken.capod.reaction.core.autoconnect.AutoConnectCondition
import eu.darken.capod.reaction.core.charged.ChargedSlotScope
import eu.darken.capod.reaction.core.conversation.ConversationAction

data class ReactionConfig(
    val autoPause: Boolean = false,
    val autoPlay: Boolean = false,
    val startMusicOnWear: Boolean = false,
    val onePodMode: Boolean = false,
    val autoConnect: Boolean = false,
    val autoConnectCondition: AutoConnectCondition = AutoConnectCondition.WHEN_SEEN,
    val showPopUpOnCaseOpen: Boolean = false,
    val showPopUpOnConnection: Boolean = false,
    val conversationAction: ConversationAction = ConversationAction.NOTHING,
    /** Percentage to lower media volume by when [conversationAction] is LOWER_VOLUME (clamped 10..90 on use). */
    val conversationVolumeReduction: Int = DEFAULT_CONVERSATION_VOLUME_REDUCTION,
    val notifyWhenCharged: Boolean = false,
    /** Battery percentage at which the charged notification fires (clamped 50..100 on use). */
    val chargedThreshold: Int = DEFAULT_CHARGED_THRESHOLD,
    val chargedSlotScope: ChargedSlotScope = ChargedSlotScope.PODS_AND_CASE,
    val notifyWhenCaseLow: Boolean = false,
    /** Case battery percentage at or below which the low case reminder fires (clamped 10..50 on use). */
    val caseLowThreshold: Int = DEFAULT_CASE_LOW_THRESHOLD,
    /** Nod answers, shake declines an incoming call, see [eu.darken.capod.reaction.core.headgesture.HeadGestureReaction]. */
    val headGestures: Boolean = false,
) {
    companion object {
        const val DEFAULT_CHARGED_THRESHOLD = 100
        const val MIN_CHARGED_THRESHOLD = 50
        const val MAX_CHARGED_THRESHOLD = 100
        const val CHARGED_THRESHOLD_STEP = 10

        const val DEFAULT_CASE_LOW_THRESHOLD = 20
        const val MIN_CASE_LOW_THRESHOLD = 10
        const val MAX_CASE_LOW_THRESHOLD = 50
        const val CASE_LOW_THRESHOLD_STEP = 10

        const val DEFAULT_CONVERSATION_VOLUME_REDUCTION = 50
        const val MIN_CONVERSATION_VOLUME_REDUCTION = 10

        /** 100% lowers media volume all the way to 0 — i.e. full mute while speaking. */
        const val MAX_CONVERSATION_VOLUME_REDUCTION = 100
    }
}

interface HasReactionConfig {
    val reactionConfig: ReactionConfig
}

fun DeviceProfile?.toReactionConfig(): ReactionConfig =
    (this as? HasReactionConfig)?.reactionConfig ?: ReactionConfig()

/**
 * The reactions in effect: without Pro, every Pro reaction falls back to its free default.
 * The stored profile keeps its values, so they come back with Pro.
 */
fun ReactionConfig.inEffect(isPro: Boolean): ReactionConfig {
    if (isPro) return this
    val free = ReactionConfig()
    return copy(
        autoPause = free.autoPause,
        autoPlay = free.autoPlay,
        startMusicOnWear = free.startMusicOnWear,
        showPopUpOnCaseOpen = free.showPopUpOnCaseOpen,
        showPopUpOnConnection = free.showPopUpOnConnection,
        conversationAction = free.conversationAction,
        notifyWhenCharged = free.notifyWhenCharged,
        notifyWhenCaseLow = free.notifyWhenCaseLow,
        headGestures = free.headGestures,
    )
}
