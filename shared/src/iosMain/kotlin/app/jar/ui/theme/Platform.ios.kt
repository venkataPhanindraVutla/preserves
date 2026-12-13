package app.jar.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled

@Composable
actual fun systemReduceMotion(): Boolean = remember { UIAccessibilityIsReduceMotionEnabled() }

actual fun blurSupported(): Boolean = !UIAccessibilityIsReduceTransparencyEnabled()
