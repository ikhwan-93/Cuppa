package com.cuppa.coffee.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Doc 01's component rules that a screenshot cannot prove: tap sizes, the
 * radio-group contract, colour never being the sole state indicator, and
 * decorative artwork staying invisible to assistive technology.
 */
class ComponentsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    /** Nothing may be exposed: no text, no label, no role. */
    private fun assertNothingExposed(what: String) {
        val exposed = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or
                SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription) or
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Role),
        ).fetchSemanticsNodes()
        assertTrue("$what must expose nothing, found ${exposed.size} node(s)", exposed.isEmpty())
    }

    @Test
    fun theBrewersRuleIsHiddenFromAssistiveTechnology() {
        compose.setContent { CuppaTheme { BrewersRule(Modifier.testTag("rule")) } }
        compose.waitForIdle()
        assertNothingExposed("the brewer's rule")
    }

    @Test
    fun theBrewerIllustrationIsDecorative() {
        compose.setContent {
            CuppaTheme {
                Column {
                    BrewerIllustration(Modifier.testTag("brewer"))
                }
            }
        }
        compose.waitForIdle()
        assertNothingExposed("the brewer illustration")
    }

    @Test
    fun aButtonIsAtLeastFortyEightByFortyEightAndItsTextIsTheName() {
        compose.setContent { CuppaTheme { CuppaButton(text = "Start brew", onClick = {}) } }
        compose.waitForIdle()

        val node = compose.onNodeWithText("Start brew")
        node.assertIsDisplayed()
        node.assertHeightIsAtLeast(48.dp)
        node.assertWidthIsAtLeast(48.dp)
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun aSegmentedControlIsARadioGroupWithOneSelectedOption() {
        compose.setContent {
            CuppaTheme {
                Segmented(
                    options = listOf("All", "Hot", "Iced"),
                    selected = "Hot",
                    label = { it },
                    onSelect = {},
                )
            }
        }
        compose.waitForIdle()

        assertEquals(
            "a segmented control is a radio group",
            3,
            compose.onAllNodes(isRadioButton).fetchSemanticsNodes().size,
        )
        assertEquals(
            "exactly one option may be selected",
            1,
            compose.onAllNodes(isSelected()).fetchSemanticsNodes().size,
        )
    }

    /**
     * Doc 01: the selected state is never colour alone. The selected option
     * must carry a check mark, and that mark must sit inside the option.
     */
    @Test
    fun theSelectedSegmentCarriesACheckMarkInsideIt() {
        compose.setContent {
            CuppaTheme {
                Segmented(
                    options = listOf("All", "Hot", "Iced"),
                    selected = "Iced",
                    label = { it },
                    onSelect = {},
                )
            }
        }
        compose.waitForIdle()

        val checks = compose.onAllNodesWithTag("segmented-check", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("the selected option must show exactly one check mark", 1, checks.size)

        val selected = compose.onNode(isSelected()).getUnclippedBoundsInRoot()
        val check = compose.onAllNodesWithTag("segmented-check", useUnmergedTree = true)[0]
            .getUnclippedBoundsInRoot()
        assertTrue(
            "the check mark must sit inside the selected option, was $check in $selected",
            check.left >= selected.left && check.right <= selected.right &&
                check.top >= selected.top && check.bottom <= selected.bottom,
        )
    }

    /** Figures are the sans face with tabular digits: numbers align, letters stay proportional. */
    @Test
    fun figuresRenderInTheSansFamilyWithTabularDigits() {
        compose.setContent {
            CuppaTheme {
                Column {
                    Figure("0123456789", Modifier.testTag("digits"))
                    Figure("1111111111", Modifier.testTag("ones"))
                    Figure("MMMMMMMMMM", Modifier.testTag("wide"))
                    Figure("iiiiiiiiii", Modifier.testTag("narrow"))
                }
            }
        }
        compose.waitForIdle()

        val digits = compose.onNodeWithTag("digits").getUnclippedBoundsInRoot()
        val ones = compose.onNodeWithTag("ones").getUnclippedBoundsInRoot()
        assertEquals(
            "tabular figures must give every digit the same advance",
            (digits.right - digits.left).value,
            (ones.right - ones.left).value,
            0.01f,
        )

        val wide = compose.onNodeWithTag("wide").getUnclippedBoundsInRoot()
        val narrow = compose.onNodeWithTag("narrow").getUnclippedBoundsInRoot()
        assertTrue(
            "figures are a sans face, so M must be wider than i",
            (wide.right - wide.left).value > (narrow.right - narrow.left).value,
        )
    }

    @Test
    fun anUnreadableLibraryShowsTheStorageNotice() {
        compose.setContent { CuppaTheme { StorageNotice(StorageNoticeState.UNREADABLE) } }
        compose.waitForIdle()

        compose.onNodeWithText("Couldn't load your saved data.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Seeded recipes are still available", substring = true).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNodes()
            .let { nodes ->
                assertTrue("the notice must be a live region", nodes.isNotEmpty())
            }
    }

    @Test
    fun noNoticeStateRendersNothing() {
        compose.setContent { CuppaTheme { StorageNotice(StorageNoticeState.NONE) } }
        compose.waitForIdle()
        assertNothingExposed("the absent storage notice")
    }

    @Test
    fun aSkeletonReservesSpaceAndNamesItself() {
        compose.setContent { CuppaTheme { Skeleton(Modifier.testTag("skeleton")) } }
        compose.waitForIdle()

        compose.onNodeWithTag("skeleton").assertHeightIsAtLeast(24.dp)
        assertTrue(
            "a skeleton must say what is loading instead of spinning",
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
    }
}
