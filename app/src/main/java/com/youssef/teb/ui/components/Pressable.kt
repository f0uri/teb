package com.youssef.teb.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import com.youssef.teb.ui.Feedback

@Composable
fun pressFeedback(enabled: Boolean = true): () -> Unit {
    val view = LocalView.current
    return remember(view, enabled) {
        { if (enabled) Feedback.tap(view) }
    }
}

@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    scale: Float = 0.95f,
    pressedColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animated by animateFloatAsState(
        targetValue = if (pressed && enabled) scale else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.7f),
        label = "press"
    )
    val tick = pressFeedback(enabled)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = animated
                scaleY = animated
            }
            .drawBehind {
                if (pressed && enabled) {
                    drawRect(pressedColor ?: Color.White.copy(alpha = 0.10f))
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled
            ) {
                tick()
                onClick()
            },
        content = content
    )
}
