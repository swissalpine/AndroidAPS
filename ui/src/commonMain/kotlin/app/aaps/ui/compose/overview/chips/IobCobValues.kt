package app.aaps.ui.compose.overview.chips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.navigation.color
import app.aaps.core.ui.compose.navigation.icon
import app.aaps.core.ui.compose.stringResource
import kotlin.math.ceil
import kotlin.math.max

/**
 * IOB and COB as big numbers, the values looked at first after BG. Beside BG they stand one above the
 * other ([stacked]) or side by side; under BG, on a narrow screen or with a large font, side by side.
 * Each is its icon and name over the value: the number big, its unit and the extended carbs still to come
 * small, see [valueText]. When the loop asks for carbs, the amount takes the place of
 * the COB icon and name, in the carbs colour and as high as the name, so the two values stay on one line
 * and nothing moves, see [carbsRequestLook]. When carbs absorbed slowly, so COB may be too high, "slow absorption"
 * stands under the COB number. A screen reader reads each as one: "IOB, 1.20 U",
 * "COB: 12 g slow absorption 45 g required". A tap on IOB opens its details.
 */
@Composable
internal fun IobCobValues(
    iobUiState: IobUiState,
    cobUiState: CobUiState,
    onIobClick: () -> Unit,
    stacked: Boolean,
    modifier: Modifier = Modifier,
    size: ValueTextSize = valueTextSizes().first()
) {
    val haptic = LocalHapticFeedback.current
    val iobLabel = stringResource(CoreUiStrings.iob)
    val cobLabel = stringResource(CoreUiStrings.cob)
    // The height of the line with the icon and the name; the carbs asked for take the same
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val nameHeight = remember(measurer, size, iobLabel, density) {
        with(density) { max(AapsSpacing.valueNameIconSize.roundToPx(), measurer.measure(iobLabel, size.name, density = density).size.height).toDp() }
    }
    val valuesWidth = iobCobValuesWidth(size)
    val request = carbsRequiredText(cobUiState.carbsReq)
    val requestLook = request?.let { carbsRequestLook(it, valuesWidth, nameHeight, size.name) }
    // Under the COB number, in the look of the carbs asked for
    val caption = slowAbsorptionText(cobUiState.slowAbsorption)?.let { it to carbsRequestLook(it, valuesWidth, nameHeight, size.name) }
    // The same for both, so the values stay on one line
    val labelHeight = maxOf(nameHeight, requestLook?.height ?: nameHeight)
    val cobDescription = if (request != null) stringResource(InterfacesStrings.confirmation_line, cobLabel, cobUiState.spokenText()) else null
    val dimmed = MaterialTheme.colorScheme.onSurfaceVariant
    val iob: @Composable (Modifier) -> Unit = { valueModifier ->
        BigValue(
            label = iobLabel,
            icon = ElementType.INSULIN.icon(),
            iconColor = ElementType.INSULIN.color(),
            value = valueText(iobUiState.text, iobUiState.text, size, dimmed),
            size = size,
            labelHeight = labelHeight,
            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onIobClick() },
            modifier = valueModifier
        )
    }
    val cob: @Composable (Modifier) -> Unit = { valueModifier ->
        BigValue(
            label = cobLabel,
            icon = ElementType.COB.icon(),
            iconColor = ElementType.COB.color(),
            value = valueText(cobUiState.headerText(), cobUiState.text, size, dimmed),
            size = size,
            labelHeight = labelHeight,
            request = if (request != null && requestLook != null) request to requestLook else null,
            caption = caption,
            description = cobDescription,
            modifier = valueModifier
        )
    }
    if (stacked) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(AapsSpacing.small),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            iob(Modifier.fillMaxWidth())
            cob(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)
        ) {
            iob(Modifier.weight(1f))
            cob(Modifier.weight(1f))
        }
    }
}

/** "45 g required", or null when no carbs are asked for. */
@Composable
internal fun carbsRequiredText(carbsReq: Int): String? =
    if (carbsReq > 0) stringResource(CoreUiStrings.carbs_required_amount, stringResource(InterfacesStrings.format_carbs, carbsReq)) else null

/** COB with the extended carbs still to come, short for the header, "47 g (24)", or only "47 g". */
@Composable
private fun CobUiState.headerText(): String =
    if (futureCarbs > 0) stringResource(CoreUiStrings.cob_with_future_carbs_short, text, futureCarbs) else text

/** "slow absorption", or null when carbs do not absorb slowly. */
@Composable
internal fun slowAbsorptionText(slowAbsorption: Boolean): String? =
    if (slowAbsorption) stringResource(CoreUiStrings.cob_slow_absorption) else null

/** COB with the extended carbs and their unit, "47 g (24 g)", for places with room, as the dialogs. */
@Composable
internal fun CobUiState.textWithFutureCarbs(): String =
    if (futureCarbs > 0) stringResource(CoreUiStrings.cob_with_future_carbs, text, stringResource(InterfacesStrings.format_carbs, futureCarbs))
    else text

/** COB with the slow absorption and the carbs asked for, in one line: "12 g slow absorption 45 g required". For a description read aloud, as the graphs have. */
@Composable
internal fun CobUiState.spokenText(): String =
    listOfNotNull(slowAbsorptionText(slowAbsorption), carbsRequiredText(carbsReq))
        .fold(textWithFutureCarbs()) { line, part -> stringResource(CoreUiStrings.value_with_unit, line, part) }

/**
 * A value with its number big and bold ([ValueTextSize.value]) and the rest - the unit, the extended carbs -
 * at the size of the name, so the number is seen first. Only the look changes, the text stays the translated
 * one. [main] is the part of [text] with the value in it ("47 g"); what is outside it ("(24)") is also shown
 * in [dimmed]. Without a number in it ("n/a", or digits the pattern does not know) all of it stays big.
 */
internal fun valueText(text: String, main: String, size: ValueTextSize, dimmed: Color): AnnotatedString =
    buildAnnotatedString {
        append(text)
        // Not found: all of it counts as the value, nothing is dimmed
        val found = if (main.isEmpty()) -1 else text.indexOf(main)
        val mainStart = if (found >= 0) found else 0
        val mainEnd = if (found >= 0) found + main.length else text.length
        val number = NUMBER.find(text.substring(mainStart, mainEnd)) ?: return@buildAnnotatedString
        val small = SpanStyle(fontSize = size.name.fontSize, fontWeight = FontWeight.Normal)
        val numberStart = mainStart + number.range.first
        val numberEnd = mainStart + number.range.last + 1
        if (numberStart > 0) addStyle(small, 0, numberStart)
        if (numberEnd < text.length) addStyle(small, numberEnd, text.length)
        if (mainStart > 0) addStyle(SpanStyle(color = dimmed), 0, mainStart)
        if (mainEnd < text.length) addStyle(SpanStyle(color = dimmed), mainEnd, text.length)
    }

/** A number as the value templates write it: "6.51", "-0.31", "1,5", "100". */
private val NUMBER = Regex("[-−]?\\d+(?:[.,]\\d+)*")

/**
 * The width the values need beside BG, at this font: the widest of the wide but usual values ("9.99 U",
 * "100 g (99)") and the names with their icons. The carbs asked for ("100 g required") take the size that fits,
 * down to two lines at the smallest one, see [carbsRequestLook], so only their amount and their longest
 * word at that size have to fit. Only the font decides, never the live values, so the header does not
 * change while it is looked at. CompactHeaderFitTest checks that this stays in step with [IobCobValues].
 */
@Composable
internal fun iobCobValuesWidth(size: ValueTextSize = valueTextSizes().first()): Dp {
    val measurer = rememberTextMeasurer()
    val noteStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
    val iob = stringResource(InterfacesStrings.format_insulin_units, EXAMPLE_IOB)
    val cob = stringResource(InterfacesStrings.format_carbs, EXAMPLE_COB)
    val cobWithFuture = stringResource(CoreUiStrings.cob_with_future_carbs_short, cob, EXAMPLE_FUTURE_CARBS)
    val note = stringResource(CoreUiStrings.carbs_required_amount, cob)
    val slowNote = stringResource(CoreUiStrings.cob_slow_absorption)
    val iobLabel = stringResource(CoreUiStrings.iob)
    val cobLabel = stringResource(CoreUiStrings.cob)
    val density = LocalDensity.current
    return remember(measurer, size, noteStyle, iob, cob, cobWithFuture, note, slowNote, iobLabel, cobLabel, density) {
        fun width(text: String, style: TextStyle) = measurer.measure(text, style, density = density).size.width
        // As shown: the number big, the rest small. The colour does not change the width. The line itself, not
        // the text's own width: with two sizes in one line that is a pixel or two more than the line needs,
        // and the values would go under BG a few dp too early.
        fun valueWidth(text: String, main: String) =
            measurer.measure(valueText(text, main, size, Color.Unspecified), size.value, density = density)
                .let { ceil(it.getLineRight(0) - it.getLineLeft(0)).toInt() }
        // The longest word of the note, the narrowest it can be without breaking a word. Only measured, the
        // text shown is the whole string. A language without spaces keeps the whole line, on the safe side.
        val noteWord = (note.split(' ') + slowNote.split(' ')).maxOf { width(it, noteStyle) }
        val widest = maxOf(
            valueWidth(iob, iob),
            valueWidth(cobWithFuture, cob),
            // The amount stays in one line: "100 / g" would be broken
            width(cob, noteStyle),
            noteWord,
            with(density) { (AapsSpacing.valueNameIconSize + AapsSpacing.small).roundToPx() } + maxOf(width(iobLabel, size.name), width(cobLabel, size.name))
        )
        // One pixel more than measured: the place beside BG is rounded to whole pixels, and a value one
        // pixel short of its width breaks into two lines
        with(density) { (widest + 1).toDp() }
    }
}

/** The text of the IOB and COB values at one size: the big number, and the name over it. */
@Immutable
internal data class ValueTextSize(val value: TextStyle, val name: TextStyle)

/**
 * The sizes of the IOB and COB values, from the smallest: the number at 16 or 22 sp, the name at 14 sp with
 * a small icon beside it; the unit after the number has the size of the name. Kept small, so BG stays the one big number and the graph gets more room. The
 * smallest is what the switch under BG is built on ([iobCobValuesWidth]); the larger one is used where it
 * fits, see [largestValueSize]. Shown and measured with the same styles, so the two cannot differ.
 */
@Composable
internal fun valueTextSizes(): List<ValueTextSize> =
    with(MaterialTheme.typography) {
        listOf(
            ValueTextSize(titleMedium.copy(fontWeight = FontWeight.Bold), labelLarge),
            ValueTextSize(titleLarge.copy(fontWeight = FontWeight.Bold), labelLarge)
        )
    }

/**
 * The largest of [valueTextSizes] at which the values fit in [available], one above the other or, with
 * [sideBySide], next to each other. The smallest when none fits: then the header puts them under BG anyway.
 */
@Composable
internal fun largestValueSize(available: Dp, sideBySide: Boolean): ValueTextSize {
    val sizes = valueTextSizes()
    // Each measured every time, so the composition stays the same whichever one fits
    val needed = sizes.map { size -> iobCobValuesWidth(size).let { if (sideBySide) it * 2 + AapsSpacing.medium else it } }
    return sizes.indices.lastOrNull { needed[it] <= available }?.let { sizes[it] } ?: sizes.first()
}

/**
 * Wide but usual values: COB above 100 g or extended carbs of 100 g and more may need the layout under BG.
 * IOB with its minus: a negative IOB is usual, after a time with less basal, and it must not get a smaller
 * number than a positive one. IOB of 10 U or more gets a smaller number, see [BigValue].
 */
private const val EXAMPLE_IOB = -9.99
private const val EXAMPLE_COB = 100
private const val EXAMPLE_FUTURE_CARBS = 99

/** How finely a value too wide for its place is made smaller. */
private val VALUE_SIZE_STEP = 1.sp

/**
 * [max] whenever the text fits at it, else as large as fits from [min] up. [TextAutoSize.StepBased] alone can
 * miss its top size: it counts the steps in pixels, and with some fonts (1.15) the last step falls a hair above
 * [max] and is not tried, so a value that fits was drawn a step smaller.
 */
private data class FullSizeFirst(val min: TextUnit, val max: TextUnit) : TextAutoSize {

    private val steps = TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = VALUE_SIZE_STEP)

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val full = performLayout(constraints, text, max)
        // As StepBased checks a text that is clipped, so both agree on what fits
        if (!full.didOverflowWidth && !full.didOverflowHeight) return max
        return with(steps) { getFontSize(constraints, text) }
    }
}

/** How the carbs asked for are shown in the place of the COB name: the style, one or two lines, and how high. */
@Immutable
internal data class RequestLook(val style: TextStyle, val maxLines: Int, val height: Dp)

/**
 * The carbs asked for, in the place of the COB icon and name and as high as them ([labelHeight]): at the
 * largest size the theme has at which [text] fits [width] in one line - the name's own size ([nameStyle]),
 * then 12 sp - and else in two lines at 11 sp, which with a large font are a little higher than
 * the name (then both names get that height). Only sizes the screen uses elsewhere, so a long translation
 * gets smaller and not cut, and no new short word is needed. [width] is the place the values are given by
 * the font ([iobCobValuesWidth]), not the live one, so the size changes only with the amount and the language.
 */
@Composable
internal fun carbsRequestLook(text: String, width: Dp, labelHeight: Dp, nameStyle: TextStyle): RequestLook {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    return remember(text, width, labelHeight, nameStyle, typography, density, measurer) {
        with(density) {
            val available = width.roundToPx()
            listOf(nameStyle, typography.labelMedium)
                // Never larger than the name it replaces
                .filter { it.fontSize <= nameStyle.fontSize }
                .map { it.copy(fontWeight = FontWeight.Medium) }
                // Wide enough, and not higher than the name: with a large font a smaller style can have a higher line
                .firstNotNullOfOrNull { style ->
                    val size = measurer.measure(text, style, softWrap = false, maxLines = 1, density = density).size
                    if (size.width <= available && size.height <= labelHeight.roundToPx()) RequestLook(style, maxLines = 1, height = size.height.toDp())
                    else null
                }
                // Two lines: with a large font they are higher than the name, then the names of both values get
                // that height, so the values stay on one line
                ?: typography.labelSmall.copy(fontWeight = FontWeight.Medium).let { style ->
                    val size = measurer.measure(text, style, maxLines = 2, constraints = Constraints(maxWidth = available), density = density).size
                    RequestLook(style, maxLines = 2, height = size.height.toDp())
                }
        }
    }
}

/**
 * A value: the icon and the name on top, the value big under them. With a [request] (the carbs asked for)
 * that takes the place of the icon and the name, at the same height, and [description] is read for all.
 */
@Composable
private fun BigValue(
    label: String,
    icon: ImageVector,
    iconColor: Color,
    value: AnnotatedString,
    size: ValueTextSize,
    labelHeight: Dp,
    modifier: Modifier,
    request: Pair<String, RequestLook>? = null,
    caption: Pair<String, RequestLook>? = null,
    description: String? = null,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        // No padding at the sides: the values are centred, the place around them is room enough
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = AapsSpacing.extraSmall)
        ) {
            if (request == null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(labelHeight)) {
                    Icon(
                        imageVector = icon,
                        // Decorative: the name beside it says the same
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(AapsSpacing.valueNameIconSize)
                    )
                    Text(
                        text = label,
                        style = size.name,
                        // The name in the colour IOB and COB have in the graphs; the number stays plain, so BG stays
                        // the one big number in colour
                        color = iconColor,
                        modifier = Modifier.padding(start = AapsSpacing.small)
                    )
                }
            } else {
                val (text, look) = request
                Box(contentAlignment = Alignment.Center, modifier = Modifier.height(labelHeight)) {
                    Text(
                        text = text,
                        style = look.style,
                        color = ElementType.CARBS.color(),
                        textAlign = TextAlign.Center,
                        maxLines = look.maxLines
                    )
                }
            }
            // Always one line: the place is made for the usual values ([iobCobValuesWidth]), and a wider one,
            // IOB above 10 U, gets a smaller number rather than its unit on a second line. Never smaller than
            // the name.
            Text(
                text = value,
                style = size.value,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = FullSizeFirst(min = size.name.fontSize, max = size.value.fontSize)
            )
            caption?.let { (text, look) ->
                Text(
                    text = text,
                    style = look.style,
                    color = ElementType.COB.color(),
                    textAlign = TextAlign.Center,
                    maxLines = look.maxLines
                )
            }
        }
    }
    val shape = MaterialTheme.shapes.medium
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = Color.Transparent, modifier = modifier, content = content)
    // Without a click it does not merge on its own. A description makes the whole one sentence, read once.
    else Surface(
        shape = shape,
        color = Color.Transparent,
        modifier = modifier.semantics(mergeDescendants = true) { if (description != null) contentDescription = description },
        content = content
    )
}
