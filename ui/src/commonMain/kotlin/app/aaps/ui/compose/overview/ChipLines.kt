package app.aaps.ui.compose.overview

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.LocalAapsScale
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.compose.overview.chips.ISF_ARROW_SIZE

/**
 * The temp target ([first]), the temp basal ([second]) and the sensitivity ([third]) beside BG, in up to
 * two lines. Each line is centred and at least as high as a chip. Where the chips go is
 * [chipLinesArrangement]. [first] may be missing and [third] may draw nothing: a line with no chip in it
 * is left out, so there is no hole. That the header keeps its height all the same is the work of
 * [ValuesOverChipLines].
 */
@Composable
internal fun ChipLines(
    gap: Dp,
    second: @Composable () -> Unit,
    third: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    first: (@Composable () -> Unit)? = null,
    /** The gap between the two values over the chips. With it the first line has two columns, as they do. */
    columnGap: Dp? = null
) {
    val lineHeight = AapsSpacing.chipHeight * LocalAapsScale.current
    Layout(contents = listOf(first ?: {}, second, third), modifier = modifier) { (firstParts, secondParts, thirdParts), constraints ->
        val a = firstParts.firstOrNull()
        val b = secondParts.first()
        val c = thirdParts.firstOrNull()
        val space = gap.roundToPx()
        val firstWidth = a?.maxIntrinsicWidth(Constraints.Infinity)
        val secondWidth = b.maxIntrinsicWidth(Constraints.Infinity)
        val thirdWidth = c?.maxIntrinsicWidth(Constraints.Infinity)
        val width =
            if (constraints.hasBoundedWidth) constraints.maxWidth
            else maxOf((firstWidth ?: 0) + space + secondWidth, thirdWidth ?: 0)
        val arrangement = chipLinesArrangement(width, space, firstWidth, secondWidth, thirdWidth)
        val loose = Constraints(maxWidth = width)
        val secondChip = b.measure(loose)
        val firstChip = a?.measure(
            if (arrangement == ChipLinesArrangement.FIRST_SHORTENED) Constraints(maxWidth = (width - space - secondChip.width).coerceAtLeast(0))
            else loose
        )
        val thirdChip = c?.measure(loose)
        val (top, bottom) =
            if (arrangement == ChipLinesArrangement.SECOND_DOWN) listOfNotNull(firstChip) to listOfNotNull(secondChip, thirdChip)
            else listOfNotNull(firstChip, secondChip) to listOfNotNull(thirdChip)
        // Only the lines with chips in them: an empty line would leave a hole, see ValuesOverChipLines
        val lines = listOf(top, bottom).filter { it.isNotEmpty() }
        val least = lineHeight.roundToPx()
        val heights = lines.map { line -> maxOf(least, line.maxOf { it.height }) }
        layout(width, heights.sum() + space * (lines.size - 1).coerceAtLeast(0)) {
            // Placed in reading order, which a screen reader follows
            var y = 0
            // Two columns as wide as those of the values over the chips, so each chip is under its value
            val column = columnGap?.let { (width - it.roundToPx()) / 2 }
            lines.forEachIndexed { index, line ->
                if (column != null && index == 0 && arrangement != ChipLinesArrangement.SECOND_DOWN && line.all { it.width <= column }) {
                    // The temp basal is always in the right column, also when there is no temp target
                    val columns = if (firstChip != null) listOf(0, width - column) else listOf(width - column)
                    line.forEachIndexed { chipIndex, chip ->
                        chip.place(columns[chipIndex] + (column - chip.width) / 2, y + (heights[index] - chip.height) / 2)
                    }
                    y += heights[index] + space
                    return@forEachIndexed
                }
                var x = (width - line.sumOf { it.width } - space * (line.size - 1)) / 2
                for (chip in line) {
                    chip.place(x, y + (heights[index] - chip.height) / 2)
                    x += chip.width + space
                }
                y += heights[index] + space
            }
        }
    }
}

/**
 * IOB and COB ([values]) over the [chips] of [ChipLines], close together with [gap] between them, the
 * whole in the middle of its place. The place is as high as with two lines of chips ([chipGap] between
 * them), or higher when the chips need more: so the header does not grow or shrink when a chip comes or
 * goes, and a line more or less moves the whole by half a line, it stays in the middle beside BG.
 */
@Composable
internal fun ValuesOverChipLines(
    gap: Dp,
    chipGap: Dp,
    values: @Composable () -> Unit,
    chips: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val lineHeight = AapsSpacing.chipHeight * LocalAapsScale.current
    Layout(contents = listOf(values, chips), modifier = modifier) { (valueParts, chipParts), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val valuesPlaced = valueParts.map { it.measure(loose) }
        val chipsPlaced = chipParts.map { it.measure(loose) }
        val space = gap.roundToPx()
        val valuesHeight = valuesPlaced.maxOfOrNull { it.height } ?: 0
        val chipsHeight = chipsPlaced.maxOfOrNull { it.height } ?: 0
        val content = valuesHeight + space + chipsHeight
        val reserved = valuesHeight + space + lineHeight.roundToPx() * 2 + chipGap.roundToPx()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(valuesPlaced.maxOfOrNull { it.width } ?: 0, chipsPlaced.maxOfOrNull { it.width } ?: 0)
        val height = maxOf(content, reserved).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            // In reading order: the values first, then the chips
            val top = (height - content) / 2
            valuesPlaced.forEach { it.place(0, top) }
            chipsPlaced.forEach { it.place(0, top + valuesHeight + space) }
        }
    }
}

/** Where the chips of [ChipLines] go. */
internal enum class ChipLinesArrangement {

    /** The temp target and the temp basal in the first line, the sensitivity in the second: the usual case */
    TOGETHER,

    /** A long temp target alone in the first line, the temp basal beside the sensitivity in the second */
    SECOND_DOWN,

    /** Both in the first line and the temp target shortened with "…", when the second line has no room either */
    FIRST_SHORTENED
}

/**
 * Where the chips of [ChipLines] go in a line of [width], with [space] between them; the widths are what
 * the chips would like, [first] and [third] null when missing. All in pixels.
 */
internal fun chipLinesArrangement(width: Int, space: Int, first: Int?, second: Int, third: Int?): ChipLinesArrangement = when {
    first == null || first + space + second <= width     -> ChipLinesArrangement.TOGETHER
    second + (third?.let { space + it } ?: 0) <= width -> ChipLinesArrangement.SECOND_DOWN
    else                                                -> ChipLinesArrangement.FIRST_SHORTENED
}

/**
 * The width [ChipLines] needs at this font for usual texts: a temp target with its time left ("10.0 (30')")
 * beside a temp basal of three digits ("200%"), and the sensitivity with its percent and the ISF going from
 * one value to another. Only the font decides, never the live chips, so the header does not change while it
 * is looked at; a longer live text moves a chip, see [chipLinesArrangement]. Measured as the chips are built:
 * ChipLinesTest checks that this stays in step with them.
 */
@Composable
internal fun chipLinesWidth(): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val density = LocalDensity.current
    val tempTarget = stringResource(InterfacesStrings.value_with_detail, EXAMPLE_TARGET, stringResource(InterfacesStrings.time_frame_minutes, EXAMPLE_TARGET_MINUTES))
    val tempBasal = stringResource(CoreUiStrings.formatPercent, EXAMPLE_TBR_PERCENT)
    val autosens = stringResource(CoreUiStrings.formatPercent, EXAMPLE_AUTOSENS_PERCENT)
    return remember(measurer, style, density, tempTarget, tempBasal, autosens) {
        with(density) {
            fun text(value: String) = measurer.measure(value, style, softWrap = false, maxLines = 1, density = density).size.width
            val icon = AapsSpacing.chipIconSize.roundToPx()
            val small = AapsSpacing.small.roundToPx()
            val medium = AapsSpacing.medium.roundToPx()
            // As TempTargetChip: padding, icon, gap, text, padding
            val tempTargetChip = medium + icon + medium + text(tempTarget) + medium
            // As TbrChip
            val tempBasalChip = medium + icon + small + text(tempBasal) + medium
            // As SensitivityChip with both its texts
            val sensitivityChip = medium + icon + medium + text(autosens) + medium + text(EXAMPLE_ISF_FROM) + ISF_ARROW_SIZE.roundToPx() + text(EXAMPLE_ISF_TO) + medium
            // One pixel more than measured, as the place is rounded to whole pixels
            (maxOf(tempTargetChip + small + tempBasalChip, sensitivityChip) + 1).toDp()
        }
    }
}

/** Usual chip texts, only measured: a temp target as for sport with half an hour left, a high temp basal, ISF values. */
private const val EXAMPLE_TARGET = "10.0"
private const val EXAMPLE_TARGET_MINUTES = 30
private const val EXAMPLE_TBR_PERCENT = 200.0
private const val EXAMPLE_AUTOSENS_PERCENT = 100.0
private const val EXAMPLE_ISF_FROM = "10.5"
private const val EXAMPLE_ISF_TO = "12.6"
