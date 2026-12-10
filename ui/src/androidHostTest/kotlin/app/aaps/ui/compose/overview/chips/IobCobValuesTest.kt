package app.aaps.ui.compose.overview.chips

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.ui.compose.testing.AapsScreenFixture
import app.aaps.ui.compose.testing.textProblemOf
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * IOB and COB as the overview shows them, see [IobCobValues]: what a screen reader says, the tap on IOB,
 * and the carbs the loop asks for, in the place of the COB name.
 *
 * The values are bare numbers - "1.20 U", "45 g" - so each is read together with its name, as one stop,
 * and the value only once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class IobCobValuesTest {

    @get:Rule
    val compose = createComposeRule()

    private val screen = AapsScreenFixture()

    private fun setValues(carbsReq: Int = 0, futureCarbs: Int = 0, slowAbsorption: Boolean = false, stacked: Boolean = true, onIobClick: () -> Unit = {}) {
        compose.setContent {
            screen.Content {
                IobCobValues(
                    iobUiState = IobUiState(text = "1.20 U", iobTotal = 1.2),
                    cobUiState = CobUiState(text = "12 g", futureCarbs = futureCarbs, carbsReq = carbsReq, cobValue = 12.0, slowAbsorption = slowAbsorption),
                    onIobClick = onIobClick,
                    stacked = stacked
                )
            }
        }
    }

    @Test
    fun iobIsReadAsOneWithItsNameAndTheValueOnce() {
        setValues()
        compose.onNode(hasText("IOB") and hasText("1.20 U")).assertExists()
        compose.onAllNodesWithText("1.20 U").assertCountEquals(1)
    }

    @Test
    fun cobIsReadAsOneWithItsNameAndTheValueOnce() {
        setValues()
        compose.onNode(hasText("COB") and hasText("12 g")).assertExists()
        compose.onAllNodesWithText("12 g").assertCountEquals(1)
    }

    @Test
    fun aTapOnIobOpensItsDetails() {
        var clicked = false
        setValues(onIobClick = { clicked = true })
        compose.onNodeWithText("1.20 U").performClick()
        assertThat(clicked).isTrue()
    }

    @Test
    fun theCarbsAskedForTakeThePlaceOfTheCobNameAndAreReadWithIt() {
        setValues(carbsReq = 45)
        compose.onNodeWithText("45 g required", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("COB", useUnmergedTree = true).assertCountEquals(0)
        // Read as one sentence, with the name that is not shown
        compose.onNodeWithContentDescription("COB: 12 g 45 g required").assertExists()
    }

    @Test
    fun nothingRequiredWhenNoCarbsAreAskedFor() {
        setValues(carbsReq = 0)
        compose.onAllNodesWithText("required", substring = true).assertCountEquals(0)
        compose.onNode(hasText("COB") and hasText("12 g")).assertExists()
    }

    @Test
    fun theExtendedCarbsStillToComeAreShownAfterTheValueAndReadWithIt() {
        setValues(futureCarbs = 24)
        compose.onNode(hasText("COB") and hasText("12 g (24)")).assertExists()
    }

    @Test
    fun noExtendedCarbsShownWhenThereAreNone() {
        setValues(futureCarbs = 0)
        compose.onAllNodesWithText("(", substring = true).assertCountEquals(0)
    }

    /** The number big and bold, the unit and the extended carbs at the size of the name, and those dimmed. */
    @Test
    fun theNumberIsBigAndTheRestSmall() {
        val size = ValueTextSize(TextStyle(fontSize = 22.sp), TextStyle(fontSize = 12.sp))
        val text = valueText("47 g (24)", "47 g", size, Color.Gray)
        fun styleAt(index: Int) = text.spanStyles.filter { index in it.start until it.end }.map { it.item }
        // The number has no span, so it keeps the big style it is shown with
        assertThat(styleAt(0)).isEmpty()
        assertThat(styleAt(3).map { it.fontSize }).contains(size.name.fontSize)
        assertThat(styleAt(3).map { it.color }).doesNotContain(Color.Gray)
        assertThat(styleAt(6).map { it.fontSize }).contains(size.name.fontSize)
        assertThat(styleAt(6).map { it.color }).contains(Color.Gray)
    }

    @Test
    fun aValueWithoutANumberStaysBig() {
        val text = valueText("n/a", "n/a", ValueTextSize(TextStyle(fontSize = 22.sp), TextStyle(fontSize = 12.sp)), Color.Gray)
        assertThat(text.spanStyles).isEmpty()
    }

    /** The carbs asked for are as high as the name they replace, so the two values stay on one line. */
    @Test
    fun sideBySideTheValuesStayOnOneLineWhenCarbsAreAskedFor() {
        setValues(carbsReq = 45, stacked = false)
        val iobTop = compose.onNodeWithText("1.20 U", useUnmergedTree = true).getBoundsInRoot().top
        val cobTop = compose.onNodeWithText("12 g", useUnmergedTree = true).getBoundsInRoot().top
        assertThat(cobTop).isEqualTo(iobTop)
        compose.onNode(hasText("IOB") and hasText("1.20 U")).assertExists()
        compose.onNodeWithContentDescription("COB: 12 g 45 g required").assertExists()
    }

    /** Slow absorption stands under the COB number, with the name still shown, and is read with the value. */
    @Test
    fun slowAbsorptionStandsUnderTheCobNumberAndIsReadWithIt() {
        setValues(slowAbsorption = true)
        compose.onNodeWithText("slow absorption", useUnmergedTree = true).assertIsDisplayed()
        val number = compose.onNodeWithText("12 g", useUnmergedTree = true).getBoundsInRoot()
        val caption = compose.onNodeWithText("slow absorption", useUnmergedTree = true).getBoundsInRoot()
        assertThat(caption.top).isAtLeast(number.bottom)
        compose.onAllNodesWithText("COB", useUnmergedTree = true).assertCountEquals(1)
        compose.onNode(hasText("COB") and hasText("12 g") and hasText("slow absorption")).assertExists()
    }

    @Test
    fun noSlowAbsorptionWhenCarbsAbsorbAsExpected() {
        setValues(slowAbsorption = false)
        compose.onAllNodesWithText("slow absorption", useUnmergedTree = true).assertCountEquals(0)
    }

    /** Under the number it does not compete with the carbs asked for in the place of the name: both are shown. */
    @Test
    fun slowAbsorptionIsShownTogetherWithTheCarbsAskedFor() {
        setValues(carbsReq = 45, slowAbsorption = true)
        compose.onNodeWithText("45 g required", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("slow absorption", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("COB: 12 g slow absorption 45 g required").assertExists()
    }

    /** Below the values, so side by side the two numbers stay on one line. */
    @Test
    fun sideBySideTheValuesStayOnOneLineWithSlowAbsorption() {
        setValues(slowAbsorption = true, stacked = false)
        val iobTop = compose.onNodeWithText("1.20 U", useUnmergedTree = true).getBoundsInRoot().top
        val cobTop = compose.onNodeWithText("12 g", useUnmergedTree = true).getBoundsInRoot().top
        assertThat(cobTop).isEqualTo(iobTop)
    }

    /**
     * At the size of the name when they fit, and smaller in two lines when even the smallest one-line size is
     * too wide.
     */
    @Test
    fun theCarbsAskedForGetSmallerWhenTheyDoNotFit() {
        val looks = mutableListOf<RequestLook>()
        var name = TextStyle.Default
        var stepAbove = TextStyle.Default
        compose.setContent {
            screen.Content {
                name = valueTextSizes().first().name
                for (width in listOf(400.dp, 20.dp)) looks += carbsRequestLook("45 g required", width, labelHeight = 30.dp, nameStyle = name)
            }
        }
        compose.waitForIdle()
        val (wide, tiny) = looks.takeLast(2)
        assertThat(wide.style.fontSize).isEqualTo(name.fontSize)
        assertThat(wide.maxLines).isEqualTo(1)
        assertThat(tiny.style.fontSize.value).isLessThan(name.fontSize.value)
        assertThat(tiny.maxLines).isEqualTo(2)
    }

    /**
     * A value wider than its place - IOB of 10 U or more - stays on one line with a smaller number, not smaller
     * than its unit; one that fits keeps its size. Before, the unit went onto a second line: "-0,05 / U".
     */
    @Test
    fun aValueTooWideForItsPlaceGetsASmallerNumberOnOneLine() {
        var width by mutableStateOf(400.dp)
        compose.setContent {
            screen.Content {
                val smallest = valueTextSizes().last()
                Box(Modifier.width(width)) {
                    IobCobValues(
                        iobUiState = IobUiState(text = "-12.50 U", iobTotal = -12.5),
                        cobUiState = CobUiState(text = "12 g", cobValue = 12.0),
                        onIobClick = {},
                        stacked = true,
                        size = smallest
                    )
                }
            }
        }
        // At full size where there is room. Told by the width: the layout a test gets keeps the style as given.
        val full = valueLayout("-12.50 U")
        assertThat(full.lineCount).isEqualTo(1)
        val fullWidth = lineWidth(full)
        val place = with(compose.density) { 70.dp.toPx() }
        assertThat(fullWidth).isGreaterThan(place)

        width = 70.dp
        compose.waitForIdle()
        val narrow = valueLayout("-12.50 U")
        assertThat(narrow.lineCount).isEqualTo(1)
        // Smaller, so it fits: whole, not cut
        assertThat(lineWidth(narrow)).isAtMost(place)
        assertThat(textProblemOf(narrow)).isNull()
    }

    private fun valueLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    private fun lineWidth(result: TextLayoutResult): Float = result.getLineRight(0) - result.getLineLeft(0)
}
