package com.doctorlestrange.store.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shared spring curves for snappy, physical interactions across DoctorLestrange.
 */
object StudioMotion {
    val PressSpring = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = Spring.StiffnessHigh
    )
    val SnappySpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )
    val SizeSpring = spring<IntSize>(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Lightweight haptic feedback wrapper around View.performHapticFeedback().
 * Requires no VIBRATE permission and automatically honors the user's system touch feedback setting.
 */
@Immutable
class StudioHaptics internal constructor(private val view: View) {
    fun tick() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun confirm() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(code)
    }

    fun toggle(checked: Boolean) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }
}

@Composable
fun rememberStudioHaptics(): StudioHaptics {
    val view = LocalView.current
    return remember(view) { StudioHaptics(view) }
}

/**
 * Zero-subcomposition GPU layer scale bounce on press implemented via Modifier.Node.
 * Avoids Modifier.composed and per-card animateFloatAsState allocations during LazyColumn flings.
 */
fun Modifier.tactilePress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.976f
): Modifier = this then TactilePressElement(interactionSource, pressedScale)

private data class TactilePressElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float
) : ModifierNodeElement<TactilePressNode>() {
    override fun create(): TactilePressNode = TactilePressNode(interactionSource, pressedScale)

    override fun update(node: TactilePressNode) {
        node.updateSource(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tactilePress"
        properties["pressedScale"] = pressedScale
    }
}

private class TactilePressNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float
) : Modifier.Node(), LayoutModifierNode {

    private val scale = Animatable(1f)
    private var collectJob: Job? = null
    private var animJob: Job? = null
    private var pressCount = 0

    override fun onAttach() {
        pressCount = 0
        coroutineScope.launch { scale.snapTo(1f) }
        startCollecting()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        animJob?.cancel()
        animJob = null
        pressCount = 0
    }

    fun updateSource(newSource: InteractionSource, newPressedScale: Float) {
        pressedScale = newPressedScale
        if (interactionSource !== newSource) {
            interactionSource = newSource
            pressCount = 0
            if (isAttached) {
                startCollecting()
                animateTo(1f)
            }
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressCount++
                        animateTo(pressedScale)
                    }
                    is PressInteraction.Release,
                    is PressInteraction.Cancel -> {
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                        if (pressCount == 0) {
                            animateTo(1f)
                        }
                    }
                }
            }
        }
    }

    private fun animateTo(target: Float) {
        animJob?.cancel()
        animJob = coroutineScope.launch {
            scale.animateTo(targetValue = target, animationSpec = StudioMotion.PressSpring)
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeRelativeWithLayer(0, 0) {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        }
    }
}
