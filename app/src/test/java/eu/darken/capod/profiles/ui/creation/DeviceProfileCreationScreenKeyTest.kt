package eu.darken.capod.profiles.ui.creation

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.pods.core.apple.PodModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class DeviceProfileCreationScreenKeyTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val storedKey = ByteArray(16) { it.toByte() }

    private fun state(identityKey: ByteArray?) = DeviceProfileCreationViewModel.State(
        isEditMode = true,
        name = "AirPods Pro",
        nameError = null,
        selectedModel = PodModel.AIRPODS_PRO2,
        availableModels = PodModel.entries,
        identityKey = identityKey,
        encryptionKey = null,
        selectedDevice = null,
        bondedDeviceItems = emptyList(),
        minimumSignalQuality = 0.15f,
        canSave = true,
    )

    @Test
    fun `a malformed key keeps the stored one, reports invalid and survives a state update`() {
        var screenState by mutableStateOf(state(storedKey))
        val keyChanges = mutableListOf<ByteArray?>()
        val validity = mutableListOf<Boolean>()

        composeRule.setContent {
            PreviewWrapper {
                DeviceProfileCreationScreen(
                    state = screenState,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    onNameChange = {},
                    onModelChange = {},
                    onDeviceChange = {},
                    onIdentityKeyChange = { keyChanges.add(it) },
                    onEncryptionKeyChange = {},
                    onSignalQualityChange = {},
                    onKeyGuide = {},
                    onKeyValidityChange = { field, isValid -> if (field == "identity") validity.add(isValid) },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.profiles_advanced_title)).performScrollTo().performClick()
        composeRule.onNode(
            hasSetTextAction() and hasText(context.getString(R.string.profiles_identity_key_label)),
        ).performScrollTo().performTextReplacement("FE-D0")

        // Same key content in a new array, as every ViewModel emission delivers it.
        composeRule.runOnIdle { screenState = state(storedKey.copyOf()) }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("FE-D0").assertCountEquals(1)
        composeRule.runOnIdle {
            assertTrue(keyChanges.isEmpty())
            assertEquals(false, validity.last())
        }
    }
}
