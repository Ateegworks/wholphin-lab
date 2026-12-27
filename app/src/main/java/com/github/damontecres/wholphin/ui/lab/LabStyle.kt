package com.github.damontecres.wholphin.ui.lab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Sahra design tokens, taken from the approved prototype (960x540, 1px = 1dp). */
object LabColors {
    val Background = Color(0xFF090B12)
    val Surface1 = Color(0xFF10131C)
    val Surface2 = Color(0xFF171A24)
    val Surface3 = Color(0xFF1A1E2A)
    val Border = Color(0xFF2B3040)
    val Text = Color(0xFFF6F1E6)
    val TextSoft = Color(0xFFC9C6C0)
    val TextMuted = Color(0xFFA09FA3)

    /** Gold = selected, active or progress. Never used for focus. */
    val Accent = Color(0xFFF2B544)
    val OnAccent = Color(0xFF17130A)
    val AccentSoft = Color(0xFFFFD27C)

    /** Cream = where the remote is. */
    val Focus = Color(0xFFFFF3D6)
    val OnFocus = Color(0xFF17130A)

    /** Glass buttons and chips on top of artwork */
    val Glass = Color(0x17FFFFFF)
    val Button = Color(0xC72C3040)
    val ProfileBlue = Color(0xFF3A5A86)
    val ImdbYellow = Color(0xFFF5C518)
    val Ready = Color(0xFF9BE8BD)
}

object LabDimens {
    /** Width of the closed left navigation */
    val railWidth = 60.dp

    /** Where page content starts, measured from the screen edge */
    val contentStart = 84.dp
    val contentEnd = 36.dp

    val posterWidth = 110.dp
    val posterHeight = 165.dp
    val wideHeight = 120.dp
    val cardRadius = 9.dp
    val cardGap = 14.dp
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
