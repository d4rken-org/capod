package eu.darken.capod.main.ui.overview

import eu.darken.capod.common.permissions.Permission
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class PermissionCardsTest : BaseTest() {

    @Test
    fun `scan and connect share one nearby devices card`() {
        val cards = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT).toPermissionCards(emptySet())

        cards.single().apply {
            group shouldBe PermissionGroup.NEARBY_DEVICES
            permissions shouldContainExactly listOf(Permission.BLUETOOTH_CONNECT, Permission.BLUETOOTH_SCAN)
            isScanBlocking shouldBe true
            key shouldBe PermissionGroup.NEARBY_DEVICES.name
            labelRes shouldBe PermissionGroup.NEARBY_DEVICES.labelRes
            descriptionRes shouldBe PermissionGroup.NEARBY_DEVICES.descriptionRes
        }
    }

    @Test
    fun `a group with one missing member requests only that member`() {
        val card = setOf(Permission.BLUETOOTH_CONNECT).toPermissionCards(emptySet()).single()

        card.group shouldBe PermissionGroup.NEARBY_DEVICES
        card.permissions shouldContainExactly listOf(Permission.BLUETOOTH_CONNECT)
        card.isScanBlocking shouldBe false
    }

    @Test
    fun `both phone permissions share one phone calls card`() {
        val card = setOf(Permission.READ_PHONE_STATE, Permission.ANSWER_PHONE_CALLS)
            .toPermissionCards(emptySet())
            .single()

        card.group shouldBe PermissionGroup.PHONE_CALLS
        card.permissions shouldContainExactly listOf(Permission.READ_PHONE_STATE, Permission.ANSWER_PHONE_CALLS)
    }

    @Test
    fun `ungrouped permissions get their own card, scan-blocking ones first`() {
        val cards = setOf(
            Permission.POST_NOTIFICATIONS,
            Permission.BLUETOOTH_SCAN,
            Permission.BLUETOOTH_CONNECT,
            Permission.IGNORE_BATTERY_OPTIMIZATION,
        ).toPermissionCards(emptySet())

        cards.map { it.key } shouldContainExactly listOf(
            PermissionGroup.NEARBY_DEVICES.name,
            Permission.IGNORE_BATTERY_OPTIMIZATION.permissionId,
            Permission.POST_NOTIFICATIONS.permissionId,
        )
    }

    @Test
    fun `android 11 location card stays on its own`() {
        val card = setOf(Permission.ACCESS_FINE_LOCATION).toPermissionCards(emptySet()).single()

        card.group shouldBe null
        card.isScanBlocking shouldBe true
        card.labelRes shouldBe Permission.ACCESS_FINE_LOCATION.labelRes
    }

    @Test
    fun `a card is permanently denied when any of its permissions is`() {
        val card = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT)
            .toPermissionCards(permanentlyDenied = setOf(Permission.BLUETOOTH_SCAN))
            .single()

        card.isPermanentlyDenied shouldBe true
    }

    @Test
    fun `an ungrouped permission can be permanently denied`() {
        setOf(Permission.POST_NOTIFICATIONS)
            .toPermissionCards(permanentlyDenied = setOf(Permission.POST_NOTIFICATIONS))
            .single()
            .isPermanentlyDenied shouldBe true
    }

    @Test
    fun `denied without rationale becomes permanently denied`() {
        emptySet<Permission>().afterPermissionResults(
            results = mapOf(Permission.POST_NOTIFICATIONS to false),
            shouldShowRationale = { false },
        ) shouldBe setOf(Permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `denied with rationale is not permanent and clears an earlier verdict`() {
        setOf(Permission.POST_NOTIFICATIONS).afterPermissionResults(
            results = mapOf(Permission.POST_NOTIFICATIONS to false),
            shouldShowRationale = { true },
        ) shouldBe emptySet()
    }

    @Test
    fun `granted clears the verdict and the rationale is not consulted`() {
        setOf(Permission.BLUETOOTH_SCAN).afterPermissionResults(
            results = mapOf(Permission.BLUETOOTH_SCAN to true),
            shouldShowRationale = { error("asked for a granted permission") },
        ) shouldBe emptySet()
    }

    @Test
    fun `permissions outside the result keep their verdict`() {
        setOf(Permission.POST_NOTIFICATIONS).afterPermissionResults(
            results = mapOf(Permission.BLUETOOTH_SCAN to false, Permission.BLUETOOTH_CONNECT to true),
            shouldShowRationale = { false },
        ) shouldBe setOf(Permission.POST_NOTIFICATIONS, Permission.BLUETOOTH_SCAN)
    }

    @Test
    fun `an empty result, a cancelled request, changes nothing`() {
        setOf(Permission.POST_NOTIFICATIONS).afterPermissionResults(
            results = emptyMap(),
            shouldShowRationale = { false },
        ) shouldBe setOf(Permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `background location is no refusal while foreground location is missing`() {
        emptySet<Permission>().afterPermissionResults(
            results = mapOf(Permission.ACCESS_BACKGROUND_LOCATION to false),
            shouldShowRationale = { false },
            missing = setOf(Permission.ACCESS_FINE_LOCATION, Permission.ACCESS_BACKGROUND_LOCATION),
        ) shouldBe emptySet()
    }

    @Test
    fun `background location can be refused once foreground location is granted`() {
        emptySet<Permission>().afterPermissionResults(
            results = mapOf(Permission.ACCESS_BACKGROUND_LOCATION to false),
            shouldShowRationale = { false },
            missing = setOf(Permission.ACCESS_BACKGROUND_LOCATION),
        ) shouldBe setOf(Permission.ACCESS_BACKGROUND_LOCATION)
    }
}
