package com.bbfg.player.ui

import kotlinx.coroutines.flow.MutableStateFlow

/** App-wide theme state so the Settings screen can retheme the whole activity. */
object ThemeState {
    val dynamic = MutableStateFlow(false)
    val darkMode = MutableStateFlow(0) // 0 = follow system, 1 = dark, 2 = light
}
