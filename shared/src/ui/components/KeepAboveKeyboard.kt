package com.zerotwodev.recall.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalDensity

/**
 * While anything inside is focused, scrolls the whole box (not just the cursor line) into view:
 * when the keyboard opens, when it changes height (a suggestion strip appears), and as [content] grows.
 * Use inside a scrolling column that has imePadding.
 */
@Composable
fun Modifier.keepAboveKeyboard(content: Any?): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboardHeight, content) {
        if (focused) requester.bringIntoView()
    }
    return this
        .bringIntoViewRequester(requester)
        .onFocusEvent { focused = it.hasFocus }
}
