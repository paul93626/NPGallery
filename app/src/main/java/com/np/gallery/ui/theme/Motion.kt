package com.np.gallery.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

// EaseOutQuint, EaseIn 은 androidx.compose.animation.core 것을 그대로 쓴다.
/** 넘침 없이 안착 (회전 등). */
val EaseOutSettle = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Material 3 emphasized decelerate. 화면이 열릴 때. */
val EmphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
