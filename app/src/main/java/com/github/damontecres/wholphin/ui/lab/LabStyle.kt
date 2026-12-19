package com.github.damontecres.wholphin.ui.lab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Wholphin Lab design tokens, taken from the approved prototype. */
object LabColors {
    val Background = Color(0xFF0E0F12)
    val Surface1 = Color(0xFF15171C)
    val Surface2 = Color(0xFF181A20)
    val Surface3 = Color(0xFF22252D)
    val Border = Color(0xFF2C3038)
    val Divider = Color(0xFF1E2128)
    val Text = Color(0xFFF2F2F2)
    val TextSoft = Color(0xFFC9CDD4)
    val TextMuted = Color(0xFFA9AEB8)
    val Accent = Color(0xFFF2B544)
    val OnAccent = Color(0xFF141414)
    val SelectedTab = Color(0xFFF2F2F2)
    val OnSelectedTab = Color(0xFF141414)
    val ProfileBlue = Color(0xFF2F4A6B)
    val ImdbYellow = Color(0xFFF5C518)
    val Pill = Color(0xB8000000)
    val Watched = Color(0xFF1F6B4A)
    val Library = Color(0xFF1F3A2B)
    val OnLibrary = Color(0xFF8FE3B0)
}

object LabDimens {
    val topNavHeight = 64.dp
    val pagePadding = 40.dp
    val posterWidth = 150.dp
    val posterHeight = 225.dp
    val wideWidth = 300.dp
    val wideHeight = 169.dp
    val cardRadius = 12.dp
}

/** Wholphin Lab: use the prototype card style on home rows */
const val LAB_CARDS = true

/** Item types drawn with the Lab card */
val labCardTypes =
    setOf(
        org.jellyfin.sdk.model.api.BaseItemKind.MOVIE,
        org.jellyfin.sdk.model.api.BaseItemKind.SERIES,
        org.jellyfin.sdk.model.api.BaseItemKind.SEASON,
        org.jellyfin.sdk.model.api.BaseItemKind.EPISODE,
        org.jellyfin.sdk.model.api.BaseItemKind.BOX_SET,
        org.jellyfin.sdk.model.api.BaseItemKind.VIDEO,
    )
