package eu.darken.capod.main.ui.equalizer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import eu.darken.capod.common.compose.PreviewWrapper
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class EqFadersTest : BaseComposeRobolectricTest() {

    private val names = listOf("Bass", "Mids", "Treble")
    private val commits = mutableListOf<Pair<Int, Int>>()

    private var levels by mutableStateOf(listOf(50, 50, 50))
    private var enabled by mutableStateOf(true)

    private fun setContent() {
        composeRule.setContent {
            PreviewWrapper {
                EqFaders(
                    levels = levels,
                    names = names,
                    enabled = enabled,
                    active = true,
                    onLevelChange = { band, level ->
                        commits += band to level
                        // Feed the write back the way the ViewModel's draft does.
                        levels = levels.toMutableList().also { it[band] = level }
                    },
                )
            }
        }
    }

    private fun swipeBassUp() {
        composeRule.onNodeWithContentDescription("Bass").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 60f)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `a drag commits exactly once, when it ends`() {
        setContent()

        swipeBassUp()

        commits shouldHaveSize 1
        commits.single().first shouldBe 0
        commits.single().second shouldBeGreaterThan 50
        commits.single().second shouldBeLessThan 100
    }

    @Test
    fun `a drag after the levels changed starts from the new level`() {
        setContent()
        swipeBassUp()
        val first = commits.single().second

        // A preset moves the bands back while the faders stay on screen.
        levels = listOf(50, 50, 50)
        composeRule.waitForIdle()
        swipeBassUp()

        commits shouldHaveSize 2
        commits[1] shouldBe (0 to first)
    }

    @Test
    fun `accessibility can set a level while editable`() {
        setContent()

        composeRule.onNodeWithContentDescription("Bass")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(80f) }

        commits shouldBe listOf(0 to 80)
    }

    @Test
    fun `read-only faders offer no way to set a level`() {
        enabled = false
        setContent()

        composeRule.onNodeWithContentDescription("Bass")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
    }

    @Test
    fun `a drag interrupted by the faders becoming read-only writes nothing`() {
        setContent()

        composeRule.onNodeWithContentDescription("Bass").performTouchInput {
            down(center)
            moveBy(Offset(0f, -60f))
        }
        enabled = false
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Bass").performTouchInput { up() }
        composeRule.waitForIdle()

        commits.shouldBeEmpty()
    }
}
