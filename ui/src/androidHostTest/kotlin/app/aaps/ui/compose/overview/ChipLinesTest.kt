package app.aaps.ui.compose.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.overview.graph.TbrState
import app.aaps.ui.compose.main.TempTargetChipState
import app.aaps.ui.compose.overview.chips.SensitivityChip
import app.aaps.ui.compose.overview.chips.SensitivityUiState
import app.aaps.ui.compose.overview.chips.TbrChip
import app.aaps.ui.compose.overview.chips.TempTargetChip
import app.aaps.ui.compose.testing.AapsScreenFixture
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.aaps.core.interfaces.R as InterfacesR
import app.aaps.core.ui.R as CoreUiR

/**
 * The chips beside BG, see [ChipLines]: no empty line, and with the values over them ([ValuesOverChipLines]) in the
 * middle of a place that does not change its height with the live chips; and [chipLinesWidth], which decides
 * whether they go there, in step with the real chips.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ChipLinesTest {

    @get:Rule
    val compose = createComposeRule()

    private val screen = AapsScreenFixture()
    private lateinit var tempTarget: String
    private lateinit var tempBasal: String
    private lateinit var autosens: String

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        // The usual texts chipLinesWidth is built on, formatted as the chips show them
        tempTarget = app.getString(InterfacesR.string.value_with_detail, "10.0", app.getString(InterfacesR.string.time_frame_minutes, 30))
        tempBasal = app.getString(CoreUiR.string.formatPercent, 200.0)
        autosens = app.getString(CoreUiR.string.formatPercent, 100.0)
    }

    /**
     * The width measured from the font is what the real chips take with the usual texts, at every font: never
     * less, or they would not fit beside BG where the rule puts them, and not more than the pixel the rule adds
     * and the rounding of each text.
     */
    @Test
    fun theWidthMeasuredIsWhatTheRealChipsTake() {
        var fontScale by mutableStateOf(1f)
        var measured = 0.dp
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                screen.Content {
                    measured = chipLinesWidth()
                    Row {
                        TempTargetChip(
                            targetText = tempTarget, state = TempTargetChipState.Active, progress = 0f, reason = TT.Reason.ACTIVITY,
                            onClick = {}, modifier = Modifier.testTag("tt")
                        )
                        TbrChip(state = TbrState.HIGH, onClick = {}, text = tempBasal, modifier = Modifier.testTag("tbr"))
                        SensitivityChip(
                            state = SensitivityUiState(asText = autosens, isfFrom = "10.5", isfTo = "12.6"),
                            onClick = {},
                            modifier = Modifier.testTag("sens")
                        )
                    }
                }
            }
        }
        for (scale in FONT_SCALES) {
            fontScale = scale
            compose.waitForIdle()
            val firstLine = width("tt") + 4.dp + width("tbr")
            val needed = maxOf(firstLine, width("sens"))
            assertThat(measured).isAtLeast(needed)
            assertThat(measured - needed).isAtMost(with(compose.density) { TOLERANCE_PX.toDp() })
        }
    }

    @Test
    fun usuallyTheTempTargetAndTheTempBasalShareTheFirstLine() {
        setLines(first = 100.dp, second = 80.dp, third = 100.dp)
        assertThat(top("second")).isEqualTo(top("first"))
        assertThat(top("third")).isGreaterThan(top("first"))
    }

    @Test
    fun aLongTempTargetSendsTheTempBasalDownAndTheLinesStayTwo() {
        setLines(first = 160.dp, second = 80.dp, third = 100.dp)
        assertThat(top("second")).isEqualTo(top("third"))
        assertThat(height()).isEqualTo(TWO_LINES)
    }

    @Test
    fun withNoTempTargetTheHeightStaysTheSame() {
        setLines(first = null, second = 80.dp, third = 100.dp)
        assertThat(height()).isEqualTo(TWO_LINES)
    }

    @Test
    fun whenNothingElseFitsTheTempTargetIsShortenedAndTheLinesStayTwo() {
        setLines(first = 160.dp, second = 80.dp, third = 150.dp)
        assertThat(top("second")).isEqualTo(top("first"))
        assertThat(width("first")).isEqualTo(200.dp - 4.dp - 80.dp)
        assertThat(height()).isEqualTo(TWO_LINES)
    }

    @Test
    fun eachLineIsCentred() {
        setLines(first = 100.dp, second = 80.dp, third = 100.dp)
        // (200 - 100 - 4 - 80) / 2 = 8, and (200 - 100) / 2 = 50
        assertThat(compose.onNodeWithTag("first").getBoundsInRoot().left).isEqualTo(8.dp)
        assertThat(compose.onNodeWithTag("third").getBoundsInRoot().left).isEqualTo(50.dp)
    }

    /** No sensitivity shown: no empty line is left under the chips. */
    @Test
    fun withNoSensitivityThereIsNoEmptyLine() {
        setLines(first = 100.dp, second = 80.dp, third = null)
        assertThat(height()).isEqualTo(CHIP)
        assertThat(top("second")).isEqualTo(top("first"))
    }

    /** One line of chips: the values and the chips close together, in the middle of the place of two lines. */
    @Test
    fun theValuesAndOneLineOfChipsAreTogetherInTheMiddle() {
        setValuesOverLines(third = null)
        // The place of two lines: 40 + 8 + 36 + 4 + 36 = 124; the content 40 + 8 + 36 = 84; (124 - 84) / 2 = 20
        assertThat(height("whole")).isEqualTo(124.dp)
        assertThat(top("values").value).isWithin(0.5f).of(20f)
        assertThat(top("second") - (top("values") + 40.dp)).isEqualTo(8.dp)
    }

    /** With the sensitivity the content fills the place: the height stays the same, the whole moves up. */
    @Test
    fun aSecondLineMovesTheWholeUpAndTheHeightStaysTheSame() {
        setValuesOverLines(third = 100.dp)
        assertThat(height("whole")).isEqualTo(124.dp)
        assertThat(top("values")).isEqualTo(0.dp)
        assertThat(top("third") - top("second")).isEqualTo(CHIP + 4.dp)
    }

    /** With a column gap each chip of the first line is in the middle of its half, as IOB and COB are over it. */
    @Test
    fun withAColumnGapEachChipIsInTheMiddleOfItsHalf() {
        compose.setContent {
            screen.Content {
                Box(Modifier.testTag("lines")) {
                    ChipLines(
                        gap = 4.dp,
                        columnGap = 8.dp,
                        modifier = Modifier.width(200.dp),
                        first = { Box(Modifier.size(60.dp, CHIP).testTag("first")) },
                        second = { Box(Modifier.size(40.dp, CHIP).testTag("second")) },
                        third = {}
                    )
                }
            }
        }
        // Halves of 96 dp: the left from 0, the right from 104
        assertThat(left("first").value).isWithin(0.5f).of(18f)
        assertThat(left("second").value).isWithin(0.5f).of(132f)
    }

    private fun left(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().left

    private fun setValuesOverLines(third: Dp?) {
        compose.setContent {
            screen.Content {
                ValuesOverChipLines(
                    gap = 8.dp,
                    chipGap = 4.dp,
                    modifier = Modifier.width(200.dp).testTag("whole"),
                    values = { Box(Modifier.size(200.dp, 40.dp).testTag("values")) },
                    chips = {
                        ChipLines(
                            gap = 4.dp,
                            modifier = Modifier.fillMaxWidth(),
                            first = { Box(Modifier.size(100.dp, CHIP).testTag("first")) },
                            second = { Box(Modifier.size(80.dp, CHIP).testTag("second")) },
                            third = { if (third != null) Box(Modifier.size(third, CHIP).testTag("third")) }
                        )
                    }
                )
            }
        }
    }

    private fun setLines(first: Dp?, second: Dp, third: Dp?) {
        compose.setContent {
            screen.Content {
                Box(Modifier.testTag("lines")) {
                    ChipLines(
                        gap = 4.dp,
                        modifier = Modifier.width(200.dp),
                        first = first?.let { { Box(Modifier.size(it, CHIP).testTag("first")) } },
                        second = { Box(Modifier.size(second, CHIP).testTag("second")) },
                        // Null draws nothing, as the sensitivity chip does without a value
                        third = { if (third != null) Box(Modifier.size(third, CHIP).testTag("third")) }
                    )
                }
            }
        }
    }

    private fun width(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().let { it.right - it.left }
    private fun top(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().top
    private fun height(tag: String = "lines") = compose.onNodeWithTag(tag).getBoundsInRoot().let { it.bottom - it.top }

    private companion object {

        /** From a small font to the largest, 2.0 on Samsung and from Android 14 */
        val FONT_SCALES = listOf(0.8f, 0.9f, 1f, 1.15f, 1.3f, 1.5f, 2f)

        /** The pixel added on purpose, the rounding of up to five texts, and a hair for float rounding */
        const val TOLERANCE_PX = 6.05f

        /** As high as a chip: AapsSpacing.chipHeight */
        val CHIP = 36.dp

        /** Two lines of chips and the gap between them */
        val TWO_LINES = CHIP + 4.dp + CHIP
    }
}
