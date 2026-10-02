package com.np.gallery.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/** Foundation owns input and accessibility; animation never delays the action. */
fun Modifier.bounceClickable(scaleDown: Float = 0.98f, onClick: () -> Unit): Modifier =
    bounceCombinedClickable(scaleDown = scaleDown, onClick = onClick)

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bounceCombinedClickable(
    scaleDown: Float = 0.98f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val currentClick by rememberUpdatedState(onClick)
    val currentLongClick by rememberUpdatedState(onLongClick)
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) scaleDown.coerceIn(0.98f, 1f) else 1f,
        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else spring(
            dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ), label = "pressFeedback"
    )
    LaunchedEffect(pressed) {
        if (pressed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onLongClick = if (onLongClick == null) null else {
                { haptic.performHapticFeedback(HapticFeedbackType.LongPress); currentLongClick?.invoke() }
            },
            onClick = { currentClick() }
        )
}
