package com.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Bridges an incoming `interiorai://...` URL (from an OS-level deep link - e.g. an email CTA)
 * into the shared Compose Multiplatform nav graph. Android resolves its intent-filter deep link
 * straight through Navigation Compose's own `navDeepLink` support with no extra code, but iOS has
 * no built-in bridge from `.onOpenURL`/`UIApplicationDelegate` into that nav graph - this object
 * is that bridge, written once in commonMain and called from the small iOS-side glue in
 * `iOSApp.swift`.
 */
object DeepLinkDispatcher {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending

    fun dispatch(url: String) {
        _pending.value = url
    }

    fun consume() {
        _pending.value = null
    }
}
