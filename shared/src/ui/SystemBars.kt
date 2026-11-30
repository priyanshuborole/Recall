package com.zerotwodev.recall.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Lets a screen that draws a photo behind the status bar ask for light status bar icons.
 * Each platform's entry point reads this; null means "follow the theme".
 */
object SystemBars {
    var lightStatusIcons: Boolean? by mutableStateOf(null)
}
