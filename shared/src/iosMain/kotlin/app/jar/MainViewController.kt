package app.jar

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.window.ComposeUIViewController
import app.jar.ui.theme.JarTheme

// iOS is not shipped in release 1: an empty themed surface keeps the target compiling.
fun MainViewController() = ComposeUIViewController { JarTheme { Box(androidx.compose.ui.Modifier) } }
