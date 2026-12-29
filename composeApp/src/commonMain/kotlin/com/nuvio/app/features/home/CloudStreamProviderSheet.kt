package com.nuvio.app.features.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Long-pressing the Home tab asks for the CloudStream provider sheet. The
 * request lives here because the navigation bar and the Home screen are
 * composed in different places; Home renders the sheet above its content
 * (below the floating navigation bar, which stays visible).
 */
internal object CloudStreamProviderSheet {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    fun show() {
        _visible.value = true
    }

    fun hide() {
        _visible.value = false
    }
}
