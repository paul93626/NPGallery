package com.np.gallery.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 이름 입력 칸 오류 시 한 번만 좌우로 흔든다 (Design Library 모션 원칙 5). */
class ErrorShake internal constructor(
    internal val offsetDp: Animatable<Float, *>,
    private val scope: CoroutineScope,
    private val reduced: Boolean
) {
    fun play() {
        if (reduced) return
        scope.launch {
            offsetDp.snapTo(0f)
            offsetDp.animateTo(0f, keyframes {
                durationMillis = 280
                -8f at 40
                8f at 100
                -5f at 160
                3f at 220
            })
        }
    }
}

@Composable
fun rememberErrorShake(): ErrorShake {
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val anim = remember { Animatable(0f) }
    return remember(reduced) { ErrorShake(anim, scope, reduced) }
}

fun Modifier.errorShake(shake: ErrorShake): Modifier =
    graphicsLayer { translationX = shake.offsetDp.value * density }

/**
 * supportingText 자리: 평소엔 안내 문구, 오류 땐 같은 자리에서 오류 문구로 바뀐다.
 * 줄이 늘 있어서 오류가 나도 다이얼로그 버튼이 밀려 내려가지 않는다.
 */
@Composable
fun NameFieldMessage(error: String?, hint: String) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = error,
        transitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else fadeIn(tween(250, delayMillis = 80)) togetherWith fadeOut(tween(250))
        },
        label = "nameFieldMessage"
    ) { msg ->
        Text(
            msg ?: hint,
            color = if (msg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
