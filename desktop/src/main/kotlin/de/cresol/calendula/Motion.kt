package de.cresol.calendula

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import java.time.LocalDate

private const val VIEW_SWITCH_DAMPING = 0.9f
private const val VIEW_SWITCH_STIFFNESS = 450f
private const val LONG_VIEW_SWITCH_STIFFNESS = 340f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberCalendarSlideSpec(): FiniteAnimationSpec<IntOffset> = MaterialTheme.motionScheme.defaultSpatialSpec()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberCalendarSizeSpec(): FiniteAnimationSpec<IntSize> = MaterialTheme.motionScheme.defaultSpatialSpec()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberCalendarFadeSpec(): FiniteAnimationSpec<Float> = MaterialTheme.motionScheme.defaultEffectsSpec()

@Composable
internal fun <T> rememberViewSwitchSpec(long: Boolean = false): FiniteAnimationSpec<T> =
    remember(long) {
        spring(
            dampingRatio = VIEW_SWITCH_DAMPING,
            stiffness = if (long) LONG_VIEW_SWITCH_STIFFNESS else VIEW_SWITCH_STIFFNESS,
        )
    }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun rememberViewMorphBoundsTransform(long: Boolean = false): BoundsTransform {
    val spec = rememberViewSwitchSpec<Rect>(long = long)
    return remember(spec) { BoundsTransform { _, _ -> spec } }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberExpandEnter(): EnterTransition {
    val sizeSpec = rememberCalendarSizeSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    return remember(sizeSpec, fadeSpec) {
        expandVertically(animationSpec = sizeSpec) + fadeIn(animationSpec = fadeSpec)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberCollapseExit(): ExitTransition {
    val sizeSpec = rememberCalendarSizeSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    return remember(sizeSpec, fadeSpec) {
        shrinkVertically(animationSpec = sizeSpec) + fadeOut(animationSpec = fadeSpec)
    }
}

internal fun directionalSlideTransition(
    forward: Boolean,
    slideSpec: FiniteAnimationSpec<IntOffset>,
    fadeSpec: FiniteAnimationSpec<Float>,
    travelFraction: Int = 5,
): ContentTransform =
    (
        slideInHorizontally(animationSpec = slideSpec) { width ->
            val delta = (width / travelFraction).coerceAtLeast(1)
            if (forward) delta else -delta
        } + fadeIn(animationSpec = fadeSpec)
    ) togetherWith (
        slideOutHorizontally(animationSpec = slideSpec) { width ->
            val delta = (width / travelFraction).coerceAtLeast(1)
            if (forward) -delta else delta
        } + fadeOut(animationSpec = fadeSpec)
    )

internal fun fadeThroughTransition(fadeSpec: FiniteAnimationSpec<Float>): ContentTransform =
    ContentTransform(
        targetContentEnter =
            fadeIn(animationSpec = fadeSpec) +
                scaleIn(initialScale = 0.98f, animationSpec = fadeSpec),
        initialContentExit =
            fadeOut(animationSpec = fadeSpec) +
                scaleOut(targetScale = 0.99f, animationSpec = fadeSpec),
        sizeTransform = SizeTransform(clip = false),
    )

internal sealed interface ViewMorphKey {
    data class Event(
        val eventId: String,
        val day: LocalDate,
    ) : ViewMorphKey

    data class Day(
        val date: LocalDate,
    ) : ViewMorphKey
}

@OptIn(ExperimentalSharedTransitionApi::class)
internal class BelowTopBarClip : SharedTransitionScope.OverlayClip {
    var top = 0f

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path = Path().apply { addRect(Rect(-FAR, top, FAR, FAR)) }

    private companion object {
        const val FAR = 1e6f
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
internal class ViewMorphScope(
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val boundsTransform: BoundsTransform,
    val fadeSpec: FiniteAnimationSpec<Float>,
    val clip: BelowTopBarClip,
    val enabled: () -> Boolean = { true },
) {
    fun gated(enabled: () -> Boolean): ViewMorphScope = ViewMorphScope(shared, visibility, boundsTransform, fadeSpec, clip, enabled)

    internal val config =
        object : SharedTransitionScope.SharedContentConfig {
            override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
                get() = enabled()
        }
}

internal val LocalViewMorph = compositionLocalOf<ViewMorphScope?> { null }

@Composable
internal fun Modifier.morphEvent(
    eventId: String,
    day: LocalDate,
    enabled: Boolean = true,
): Modifier = morphEvent(ViewMorphKey.Event(eventId, day), enabled)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.morphEvent(
    key: ViewMorphKey.Event,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val morph = LocalViewMorph.current ?: return this
    return with(morph.shared) {
        this@morphEvent.sharedBounds(
            sharedContentState = rememberSharedContentState(key, morph.config),
            animatedVisibilityScope = morph.visibility,
            enter = fadeIn(morph.fadeSpec),
            exit = fadeOut(morph.fadeSpec),
            boundsTransform = morph.boundsTransform,
            clipInOverlayDuringTransition = morph.clip,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            zIndexInOverlay = 1f,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.morphDay(
    date: LocalDate,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val morph = LocalViewMorph.current ?: return this
    return with(morph.shared) {
        this@morphDay.sharedBounds(
            sharedContentState = rememberSharedContentState(ViewMorphKey.Day(date), morph.config),
            animatedVisibilityScope = morph.visibility,
            enter = fadeIn(morph.fadeSpec),
            exit = fadeOut(morph.fadeSpec),
            boundsTransform = morph.boundsTransform,
            clipInOverlayDuringTransition = morph.clip,
            zIndexInOverlay = 1f,
        )
    }
}

internal sealed interface MonthMorphKey {
    data class Cell(
        val date: LocalDate,
    ) : MonthMorphKey

    data class DayNumber(
        val date: LocalDate,
    ) : MonthMorphKey

    data class Event(
        val date: LocalDate,
        val eventId: String,
    ) : MonthMorphKey

    data class Overflow(
        val date: LocalDate,
    ) : MonthMorphKey

    data class Selection(
        val date: LocalDate,
    ) : MonthMorphKey
}

@OptIn(ExperimentalSharedTransitionApi::class)
internal class MonthMorphScope(
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val boundsTransform: BoundsTransform,
)

internal val LocalMonthMorph = compositionLocalOf<MonthMorphScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun monthMorphInFlight(): Boolean {
    val morph = LocalMonthMorph.current ?: return false
    return morph.shared.isTransitionActive
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.morphMonthElement(key: MonthMorphKey): Modifier {
    val morph = LocalMonthMorph.current ?: return this
    return with(morph.shared) {
        this@morphMonthElement.sharedElement(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = morph.visibility,
            boundsTransform = morph.boundsTransform,
            renderInOverlayDuringTransition = false,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.morphMonthBounds(key: MonthMorphKey): Modifier {
    val morph = LocalMonthMorph.current ?: return this
    return with(morph.shared) {
        this@morphMonthBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = morph.visibility,
            enter = fadeIn(),
            exit = fadeOut(),
            boundsTransform = morph.boundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            renderInOverlayDuringTransition = false,
        )
    }
}

@Composable
internal fun WithViewMorph(
    scope: ViewMorphScope?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalViewMorph provides scope, content = content)
}
