package de.cresol.calendula

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize

/**
 * Clickable grouped-list row whose shape morphs into a stadium pill while held,
 * with no ripple overlay. Hover and press lighten the row through a state-layer
 * tint, and the pressed fill steps up to a higher container tone.
 */
@Composable
internal fun MorphPressSurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    pressedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = LocalContentColor.current,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val morphProgress by
        animateFloatAsState(
            targetValue = if (pressed && enabled) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "row-press-morph",
        )
    val hoverColor = lerp(containerColor, contentColor, HOVER_STATE_LAYER_ALPHA)
    val pressColor =
        if (pressedContainerColor == containerColor) {
            lerp(containerColor, contentColor, PRESS_STATE_LAYER_ALPHA)
        } else {
            pressedContainerColor
        }
    val container by
        animateColorAsState(
            targetValue =
                when {
                    pressed && enabled -> pressColor
                    hovered && enabled -> hoverColor
                    else -> containerColor
                },
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "row-container",
        )
    val restShape = shape as? CornerBasedShape
    val targetCornerDp = with(density) { (sizePx.height / 2f).toDp() }

    val animatedShape: Shape =
        if (restShape != null && sizePx != IntSize.Zero) {
            val bounds = Size(sizePx.width.toFloat(), sizePx.height.toFloat())
            RoundedCornerShape(
                topStart = morphedCorner(density, restShape.topStart, bounds, targetCornerDp, morphProgress),
                topEnd = morphedCorner(density, restShape.topEnd, bounds, targetCornerDp, morphProgress),
                bottomStart = morphedCorner(density, restShape.bottomStart, bounds, targetCornerDp, morphProgress),
                bottomEnd = morphedCorner(density, restShape.bottomEnd, bounds, targetCornerDp, morphProgress),
            )
        } else {
            shape
        }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier =
                modifier
                    .onSizeChanged { sizePx = it }
                    .clip(animatedShape)
                    .background(container)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    ),
        ) {
            content()
        }
    }
}

private fun morphedCorner(
    density: Density,
    corner: CornerSize,
    bounds: Size,
    targetDp: Dp,
    progress: Float,
): Dp =
    with(density) {
        val restDp = corner.toPx(bounds, this).toDp()
        restDp + (targetDp - restDp) * progress
    }

private const val HOVER_STATE_LAYER_ALPHA = 0.08f
private const val PRESS_STATE_LAYER_ALPHA = 0.12f
