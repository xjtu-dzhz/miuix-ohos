// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.nav.gesture

import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.OnBackCompletedFallback

/** A single host input. NavDisplay and overlays share the dispatcher and own their transitions. */
class HarmonyBackDispatcher : NavigationEventDispatcherOwner {
    private var consumed = false
    private var dispatching = false
    private var tracking = false
    private var disposed = false
    override val navigationEventDispatcher = NavigationEventDispatcher(
        OnBackCompletedFallback { consumed = false },
    )
    private val input = DirectNavigationEventInput().also(navigationEventDispatcher::addInput)

    fun start(event: NavigationEvent) {
        if (!disposed && !tracking) {
            tracking = true
            input.backStarted(event)
        }
    }

    fun progress(event: NavigationEvent) {
        if (tracking) input.backProgressed(event)
    }

    fun cancel() {
        if (!tracking) return
        // A cancellation handler may synchronously release its owner.
        tracking = false
        input.backCancelled()
    }

    fun complete(): Boolean {
        if (disposed) return false
        if (dispatching) return true
        dispatching = true
        tracking = false
        consumed = true
        return try {
            input.backCompleted()
            consumed
        } finally {
            dispatching = false
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        try {
            cancel()
        } finally {
            navigationEventDispatcher.dispose()
        }
    }
}
