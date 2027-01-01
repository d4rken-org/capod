package eu.darken.capod.main.ui.overview

import androidx.annotation.StringRes
import eu.darken.capod.R
import eu.darken.capod.common.permissions.Permission

/** Permissions that share one system dialog and therefore get one dashboard card. */
enum class PermissionGroup(
    val members: Set<Permission>,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    NEARBY_DEVICES(
        members = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT),
        labelRes = R.string.permission_nearby_devices_label,
        descriptionRes = R.string.permission_nearby_devices_description,
    ),
    PHONE_CALLS(
        members = setOf(Permission.READ_PHONE_STATE, Permission.ANSWER_PHONE_CALLS),
        labelRes = R.string.permission_phone_calls_label,
        descriptionRes = R.string.permission_phone_calls_description,
    ),
}

/**
 * One dashboard permission card. [permissions] are the missing ones it requests together.
 * [isPermanentlyDenied]: Android refused the last request without showing its dialog.
 */
data class PermissionCardItem(
    val permissions: List<Permission>,
    val group: PermissionGroup?,
    val isPermanentlyDenied: Boolean,
) {
    val primary: Permission get() = permissions.first()
    val key: String get() = group?.name ?: primary.permissionId
    val isScanBlocking: Boolean get() = permissions.any { it.isScanBlocking }
    @get:StringRes val labelRes: Int get() = group?.labelRes ?: primary.labelRes
    @get:StringRes val descriptionRes: Int get() = group?.descriptionRes ?: primary.descriptionRes
}

/** Groups these missing permissions into cards, scan-blocking cards first, otherwise in [Permission] order. */
fun Set<Permission>.toPermissionCards(permanentlyDenied: Set<Permission>): List<PermissionCardItem> {
    val cards = mutableListOf<PermissionCardItem>()
    val grouped = mutableSetOf<PermissionGroup>()
    Permission.entries.filter { it in this }.forEach { permission ->
        val group = PermissionGroup.entries.firstOrNull { permission in it.members }
        when {
            group == null -> cards += PermissionCardItem(
                permissions = listOf(permission),
                group = null,
                isPermanentlyDenied = permission in permanentlyDenied,
            )

            grouped.add(group) -> {
                val members = Permission.entries.filter { it in group.members && it in this }
                cards += PermissionCardItem(
                    permissions = members,
                    group = group,
                    isPermanentlyDenied = members.any { it in permanentlyDenied },
                )
            }
        }
    }
    return cards.sortedByDescending { it.isScanBlocking }
}

/**
 * Updates the set of permanently denied permissions after a request came back with [results].
 * A denial counts as permanent when Android wouldn't show a rationale any more.
 *
 * ```
 * denied, rationale false  -> added      (Android stopped asking)
 * denied, rationale true   -> removed    (first denial, Android still asks)
 * granted                  -> removed
 * ```
 *
 * Background location is the exception while foreground location is still [missing]: Android 10 and 11
 * turn that request down without a dialog, which is no refusal.
 */
fun Set<Permission>.afterPermissionResults(
    results: Map<Permission, Boolean>,
    shouldShowRationale: (Permission) -> Boolean,
    missing: Set<Permission> = emptySet(),
): Set<Permission> {
    val updated = toMutableSet()
    results.forEach { (permission, granted) ->
        val waitsForForeground = permission == Permission.ACCESS_BACKGROUND_LOCATION &&
            Permission.ACCESS_FINE_LOCATION in missing
        if (!granted && !waitsForForeground && !shouldShowRationale(permission)) {
            updated += permission
        } else {
            updated -= permission
        }
    }
    return updated
}
