package de.cresol.calendula

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.ResourceFont
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shape and type tokens shared by the desktop surfaces. The values mirror
 * Calendula for Android's Material 3 Expressive components: 4 dp event chips,
 * 12 dp month cells, 22 dp grouped rows, and the tightened label tracking.
 */
internal object CalendulaTokens {
    val EventChipCorner = 4.dp
    val MonthCellCorner = 12.dp
    val GroupedCorner = 22.dp
    val GroupedInnerCorner = 6.dp
    val TimelineCorner = 16.dp
    val DrawerCorner = 16.dp
    val DrawerWidth = 360.dp
    val GroupedInset = 16.dp
    val GroupedGap = 2.dp
    val PopupMenuCorner = 16.dp
    val CalendarChipSize = 40.dp
    val CalendarGlyphSize = 22.dp
    val AllDayRowHeight = 20.dp
    val MonthEventRowHeight = 18.dp
    val MonthDayNumberHeight = 22.dp
    val MonthWeekRowHeight = 112.dp
    val ListRowMinHeight = 72.dp
    val AgendaRowMinHeight = ListRowMinHeight
    val EventListTitleSize = 16.sp
    val EventListSubtitleSize = 14.sp
    val DateSlotSize = 28.dp
    val NowDotSize = 8.dp
    val NowLineWidth = 2.dp
}

/** A chip whose cut edges are squared so a continuation reads across days. */
internal fun timedBlockShape(
    continuesBefore: Boolean,
    continuesAfter: Boolean,
): Shape =
    RoundedCornerShape(
        topStart = if (continuesBefore) 0.dp else CalendulaTokens.EventChipCorner,
        topEnd = if (continuesBefore) 0.dp else CalendulaTokens.EventChipCorner,
        bottomStart = if (continuesAfter) 0.dp else CalendulaTokens.EventChipCorner,
        bottomEnd = if (continuesAfter) 0.dp else CalendulaTokens.EventChipCorner,
    )

/** A month or all-day bar whose cut edges are squared at week boundaries. */
internal fun monthBarShape(
    continuesLeft: Boolean,
    continuesRight: Boolean,
): Shape =
    RoundedCornerShape(
        topStart = if (continuesLeft) 0.dp else CalendulaTokens.EventChipCorner,
        bottomStart = if (continuesLeft) 0.dp else CalendulaTokens.EventChipCorner,
        topEnd = if (continuesRight) 0.dp else CalendulaTokens.EventChipCorner,
        bottomEnd = if (continuesRight) 0.dp else CalendulaTokens.EventChipCorner,
    )

/** Segmented card shape for rows inside a grouped Material 3 Expressive list. */
internal fun groupedRowShape(
    index: Int,
    count: Int,
): Shape =
    when {
        count <= 1 -> RoundedCornerShape(CalendulaTokens.GroupedCorner)
        index <= 0 ->
            RoundedCornerShape(
                topStart = CalendulaTokens.GroupedCorner,
                topEnd = CalendulaTokens.GroupedCorner,
                bottomStart = CalendulaTokens.GroupedInnerCorner,
                bottomEnd = CalendulaTokens.GroupedInnerCorner,
            )
        index >= count - 1 ->
            RoundedCornerShape(
                topStart = CalendulaTokens.GroupedInnerCorner,
                topEnd = CalendulaTokens.GroupedInnerCorner,
                bottomStart = CalendulaTokens.GroupedCorner,
                bottomEnd = CalendulaTokens.GroupedCorner,
            )
        else -> RoundedCornerShape(CalendulaTokens.GroupedInnerCorner)
    }

/** Bundled Roboto font family matching Calendula for Android's system typeface. */
internal val CalendulaFontFamily: FontFamily =
    FontFamily(
        ResourceFont("fonts/Roboto-Regular.ttf", FontWeight.Normal),
        ResourceFont("fonts/Roboto-Medium.ttf", FontWeight.Medium),
        ResourceFont("fonts/Roboto-Bold.ttf", FontWeight.Bold),
    )

private val AtkinsonFontFamily: FontFamily =
    FontFamily(
        ResourceFont("fonts/AtkinsonHyperlegible-Regular.ttf", FontWeight.Normal),
        ResourceFont("fonts/AtkinsonHyperlegible-Bold.ttf", FontWeight.Bold),
    )

private val LoraFontFamily: FontFamily =
    FontFamily(
        ResourceFont("fonts/Lora.ttf", FontWeight.Normal),
        ResourceFont("fonts/Lora.ttf", FontWeight.Medium),
        ResourceFont("fonts/Lora.ttf", FontWeight.SemiBold),
        ResourceFont("fonts/Lora.ttf", FontWeight.Bold),
    )

private val JetBrainsMonoFontFamily: FontFamily =
    FontFamily(
        ResourceFont("fonts/JetBrainsMono-Regular.ttf", FontWeight.Normal),
        ResourceFont("fonts/JetBrainsMono-Bold.ttf", FontWeight.Bold),
    )

internal fun AppFont.fontFamily(): FontFamily =
    when (this) {
        AppFont.SYSTEM -> CalendulaFontFamily
        AppFont.ATKINSON -> AtkinsonFontFamily
        AppFont.LORA -> LoraFontFamily
        AppFont.JETBRAINS_MONO -> JetBrainsMonoFontFamily
        AppFont.CUSTOM -> CalendulaFontFamily
    }

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
    )

/**
 * Material 3's default scale using the bundled Roboto font family and the
 * Android app's label tracking, matching Android's system typeface.
 */
internal val CalendulaTypography: Typography =
    Typography().withFontFamily(CalendulaFontFamily).let { base ->
        base.copy(
            labelMedium = base.labelMedium.copy(letterSpacing = 0.1.sp),
            labelSmall = base.labelSmall.copy(letterSpacing = 0.1.sp),
        )
    }

/** Build the Material type scale from independent heading and body font choices. */
internal fun calendulaTypography(
    headingFont: AppFont = AppFont.SYSTEM,
    bodyFont: AppFont = AppFont.SYSTEM,
    headingCustomFamily: FontFamily? = null,
    bodyCustomFamily: FontFamily? = null,
): Typography {
    val headingFamily =
        if (headingFont == AppFont.CUSTOM) headingCustomFamily ?: CalendulaFontFamily else headingFont.fontFamily()
    val bodyFamily =
        if (bodyFont == AppFont.CUSTOM) bodyCustomFamily ?: CalendulaFontFamily else bodyFont.fontFamily()
    if (headingFont == AppFont.SYSTEM && bodyFont == AppFont.SYSTEM) return CalendulaTypography
    if (headingFamily == CalendulaFontFamily && bodyFamily == CalendulaFontFamily) return CalendulaTypography
    val base = CalendulaTypography

    fun TextStyle.withFamily(fontFamily: FontFamily): TextStyle = copy(fontFamily = fontFamily)
    return base.copy(
        displayLarge = base.displayLarge.withFamily(headingFamily),
        displayMedium = base.displayMedium.withFamily(headingFamily),
        displaySmall = base.displaySmall.withFamily(headingFamily),
        headlineLarge = base.headlineLarge.withFamily(headingFamily),
        headlineMedium = base.headlineMedium.withFamily(headingFamily),
        headlineSmall = base.headlineSmall.withFamily(headingFamily),
        titleLarge = base.titleLarge.withFamily(bodyFamily),
        titleMedium = base.titleMedium.withFamily(bodyFamily),
        titleSmall = base.titleSmall.withFamily(bodyFamily),
        bodyLarge = base.bodyLarge.withFamily(bodyFamily),
        bodyMedium = base.bodyMedium.withFamily(bodyFamily),
        bodySmall = base.bodySmall.withFamily(bodyFamily),
        labelLarge = base.labelLarge.withFamily(bodyFamily),
        labelMedium = base.labelMedium.withFamily(bodyFamily),
        labelSmall = base.labelSmall.withFamily(bodyFamily),
    )
}

/** Inline equivalents of Android's grouped picker rows, distinct from menu actions. */
internal val Typography.pickerOption: TextStyle
    get() = bodyLarge

/** Keep the time lighter than the title even when the font has no medium face. */
private val EventTimeStyle = SpanStyle(fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

internal fun TextStyle.eventTime(): TextStyle = merge(EventTimeStyle)

internal fun Color.eventTimeInk(): Color = copy(alpha = alpha * 0.8f)

internal fun eventChipLabel(
    title: String,
    time: String?,
    ink: Color,
): AnnotatedString =
    buildAnnotatedString {
        if (time != null) {
            withStyle(EventTimeStyle.copy(color = ink.eventTimeInk())) { append(time) }
            append(' ')
        }
        append(title)
    }

private val TrimmedLines =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    )

/** Removes extra vertical leading on compact event chips while preserving interior line spacing. */
internal fun TextStyle.trimmedLines(): TextStyle = copy(lineHeightStyle = TrimmedLines)
