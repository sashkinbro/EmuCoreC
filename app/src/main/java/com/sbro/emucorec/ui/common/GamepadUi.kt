package com.sbro.emucorec.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// EmuCoreC has no gamepad/TV navigation layer yet. These keep the shared Hub and Store screens (ported
// from EmuCoreX) source-compatible with it: focus highlighting and shoulder-button tab switching are no-ops.

enum class GamepadFocusHighlightMode {
    ConnectedGamepadOnly,
    Always
}

@Suppress("UNUSED_PARAMETER")
fun Modifier.gamepadFocusableCard(
    enabled: Boolean = true,
    shape: Shape? = null,
    interactionSource: MutableInteractionSource? = null,
    addFocusTarget: Boolean = true,
    focusHighlightMode: GamepadFocusHighlightMode = GamepadFocusHighlightMode.ConnectedGamepadOnly,
    showIdleBorder: Boolean = true
): Modifier = this

@Suppress("UNUSED_PARAMETER")
fun Modifier.tvGamepadFocusableCard(
    shape: Shape? = null,
    interactionSource: MutableInteractionSource? = null,
    addFocusTarget: Boolean = true
): Modifier = this

fun Modifier.tvFocusGroup(): Modifier = this

@Suppress("UNUSED_PARAMETER")
@Composable
fun ProvideGamepadShoulderActions(
    enabled: Boolean = true,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
fun RequestFocusOnResume(
    focusRequester: FocusRequester,
    enabled: Boolean = true
) = Unit

/**
 * A soft shadow drawn only outside [shape], about as deep as an [elevation] shadow. An elevation shadow is
 * drawn under the whole panel, so on a translucent panel (light, glass and OSD styles) it showed through
 * as a grey fill with a pale band across the middle. This one never reaches inside the shape.
 */
internal fun Modifier.outsideShadow(shape: Shape, elevation: Dp = 14.dp): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val depth = elevation.toPx()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        // Opaque, so the shadow keeps its own alpha; the fill is inside the shape and clipped away.
        color = android.graphics.Color.BLACK
        setShadowLayer(depth * 0.85f, 0f, depth * 0.22f, Color.Black.copy(alpha = 0.22f).toArgb())
    }
    onDrawBehind {
        clipPath(path, clipOp = ClipOp.Difference) {
            drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), paint) }
        }
    }
}
