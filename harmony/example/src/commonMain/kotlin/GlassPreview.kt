// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package sample

internal enum class GlassDemo { Dialog, Sheet, HalfSheet }

/** A new preview owns its exit callback, even if the same demo reopens. */
internal class GlassPreview private constructor(val demo: GlassDemo?, val visible: Boolean) {
    constructor(demo: GlassDemo? = null) : this(demo, demo != null)

    val needsBackdrop: Boolean get() = demo != null

    fun dismiss(owner: GlassPreview): GlassPreview =
        if (this === owner && visible) GlassPreview(demo, false) else this

    fun finish(owner: GlassPreview): GlassPreview =
        if (this === owner && !visible) GlassPreview() else this
}
