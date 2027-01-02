package eu.darken.capod.profiles.ui.creation

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.pods.core.apple.PodModel
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest
import java.time.Instant

class DeviceProfileCreationScreenPickerTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val pods = BluetoothDevice2(
        address = "AA:BB:CC:DD:EE:FF",
        name = "Pod Pro",
        seenFirstAt = Instant.parse("2026-04-05T18:00:00Z"),
    )

    private fun state(selected: BluetoothDevice2?) = DeviceProfileCreationViewModel.State(
        isEditMode = true,
        name = "My Headphones",
        nameError = null,
        selectedModel = PodModel.UNKNOWN,
        availableModels = PodModel.entries,
        identityKey = null,
        encryptionKey = null,
        selectedDevice = selected,
        bondedDeviceItems = listOf(
            DeviceProfileCreationViewModel.BondedDeviceItem(device = pods, claimedByProfile = null, isApple = true),
        ),
        minimumSignalQuality = 0.15f,
        canSave = true,
    )

    @Test
    fun `picking the paired device clears the field's focus`() {
        var screenState by mutableStateOf(state(selected = null))

        composeRule.setContent {
            PreviewWrapper {
                DeviceProfileCreationScreen(
                    state = screenState,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    onNameChange = {},
                    onModelChange = {},
                    onDeviceChange = { screenState = state(selected = it) },
                    onIdentityKeyChange = {},
                    onEncryptionKeyChange = {},
                    onSignalQualityChange = {},
                    onKeyGuide = {},
                    onKeyValidityChange = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.profiles_paired_device_placeholder)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.profiles_paired_device_placeholder)).assertIsFocused()

        composeRule.onNodeWithText("Pod Pro").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Pod Pro").assertIsNotFocused()
    }

    @Test
    fun `the picker opens only after beforeExpand, and reports its closing`() {
        val events = mutableListOf<String>()

        composeRule.setContent {
            PreviewWrapper {
                PairedDeviceCard(
                    enabled = true,
                    selectedDevice = null,
                    bondedDeviceItems = state(selected = null).bondedDeviceItems,
                    openPicker = false,
                    onDeviceChange = { events += "picked" },
                    onOpenBluetoothSettings = {},
                    beforeExpand = {
                        events += "beforeExpand"
                        true
                    },
                    onCollapse = { events += "collapsed" },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.profiles_paired_device_placeholder)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pod Pro").performClick()
        composeRule.waitForIdle()

        events shouldBe listOf("beforeExpand", "picked", "collapsed")
    }

    @Test
    fun `openPicker opens the picker once, after beforeExpand`() {
        var expansions = 0

        composeRule.setContent {
            PreviewWrapper {
                PairedDeviceCard(
                    enabled = true,
                    selectedDevice = null,
                    bondedDeviceItems = state(selected = null).bondedDeviceItems,
                    openPicker = true,
                    onDeviceChange = {},
                    onOpenBluetoothSettings = {},
                    beforeExpand = {
                        expansions++
                        true
                    },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Pod Pro").assertExists()
        expansions shouldBe 1
    }

    @Test
    fun `the menu waits for beforeExpand`() {
        val gate = CompletableDeferred<Unit>()
        var preparations = 0

        composeRule.setContent {
            PreviewWrapper {
                PairedDeviceCard(
                    enabled = true,
                    selectedDevice = null,
                    bondedDeviceItems = state(selected = null).bondedDeviceItems,
                    openPicker = false,
                    onDeviceChange = {},
                    onOpenBluetoothSettings = {},
                    beforeExpand = {
                        preparations++
                        gate.await()
                        true
                    },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.profiles_paired_device_placeholder)).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Pod Pro").assertCountEquals(0)

        gate.complete(Unit)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Pod Pro").assertExists()
        preparations shouldBe 1
    }

    @Test
    fun `disabled while beforeExpand runs, the menu stays closed and the preparation is undone`() {
        val gate = CompletableDeferred<Unit>()
        var enabled by mutableStateOf(true)
        var collapses = 0

        composeRule.setContent {
            PreviewWrapper {
                PairedDeviceCard(
                    enabled = enabled,
                    selectedDevice = null,
                    bondedDeviceItems = state(selected = null).bondedDeviceItems,
                    openPicker = true,
                    onDeviceChange = {},
                    onOpenBluetoothSettings = {},
                    beforeExpand = {
                        gate.await()
                        true
                    },
                    onCollapse = { collapses++ },
                )
            }
        }
        composeRule.waitForIdle()

        enabled = false
        gate.complete(Unit)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Pod Pro").assertCountEquals(0)
        collapses shouldBe 1
    }

    @Test
    fun `when beforeExpand declines, the menu stays closed and the preparation is undone`() {
        var collapses = 0

        composeRule.setContent {
            PreviewWrapper {
                PairedDeviceCard(
                    enabled = true,
                    selectedDevice = null,
                    bondedDeviceItems = state(selected = null).bondedDeviceItems,
                    openPicker = true,
                    onDeviceChange = {},
                    onOpenBluetoothSettings = {},
                    beforeExpand = { false },
                    onCollapse = { collapses++ },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Pod Pro").assertCountEquals(0)
        collapses shouldBe 1
    }
}
