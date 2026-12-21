package app.done.dynamic.ui.stage

import androidx.compose.ui.graphics.Color

/** The playlist mark ("GOLD") lives in core, shared with the phone; its colour is an ARGB long there. */
typealias PlaylistMark = app.done.dynamic.core.ui.stage.PlaylistMark

val PlaylistMark.color: Color get() = Color(argb)
