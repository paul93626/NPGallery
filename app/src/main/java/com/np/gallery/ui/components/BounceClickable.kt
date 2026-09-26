package com.np.gallery.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * SmoothUI.dev 시안 A: 카드 및 버튼 탭 바운스 인터랙션 (Spring Elastic Bounce)
 * - 터치 즉시 0.92x 로 압축되며 가벼운 햅틱 진동 피드백
 * - 손을 떼는 순간 쫀득한 스프링 탄성(MediumBouncy)으로 복원
 * - 빠른 탭 시에도 눈에 확실히 띌 수 있도록 탄성 모션 연출 후 onClick 실행
 */

fun Modifier.bounceClickable(
    scaleDown: Float = 0.92f,
    onClick: () -> Unit
): Modifier = bounceCombinedClickable(
    scaleDown = scaleDown,
    onLongClick = null,
    onClick = onClick
)

fun Modifier.bounceCombinedClickable(
    scaleDown: Float = 0.92f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val hasLongClick = onLongClick != null

    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(hasLongClick) {
            detectTapGestures(
                onPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val pressJob = scope.launch {
                        scale.animateTo(
                            targetValue = scaleDown,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessHigh
                            )
                        )
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressJob.cancel()
                        scope.launch {
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                    }
                },
                onLongPress = if (hasLongClick) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnLongClick?.invoke()
                    }
                } else null,
                onTap = {
                    scope.launch {
                        // 탭 시에도 즉시 눈에 띄는 바운스 모션 연출
                        scale.animateTo(
                            targetValue = scaleDown,
                            animationSpec = tween(35)
                        )
                        scale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    scope.launch {
                        delay(60)
                        currentOnClick()
                    }
                }
            )
        }
}
