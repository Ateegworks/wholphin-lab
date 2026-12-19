package com.github.damontecres.wholphin.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.lab.LabCardModel
import com.github.damontecres.wholphin.ui.lab.LabHeroModel
import com.github.damontecres.wholphin.ui.lab.LabNavItem
import com.github.damontecres.wholphin.ui.lab.LabColors
import com.github.damontecres.wholphin.ui.lab.LabDimens
import com.github.damontecres.wholphin.ui.lab.LabPosterCard

object LabSamples {
    val nav =
        listOf(
            LabNavItem("home", "Home", true) {},
            LabNavItem("search", "Search", false) {},
            LabNavItem("movies", "Movies", false) {},
            LabNavItem("shows", "Shows", false) {},
            LabNavItem("anime", "Anime", false) {},
            LabNavItem("fav", "My List", false) {},
            LabNavItem("settings", "Settings", false) {},
        )
    val hero =
        LabHeroModel(
            kicker = listOf("In library", "RESUME"),
            title = "Severance",
            subtitle = "S2 · E4 · Woe's Hollow",
            rating = "8.7",
            critic = 96,
            meta = "2022 · Drama, Sci-Fi · United States · ~50m/ep · TV-MA",
            overview = "Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives.",
        )

    val continueWatching =
        listOf(
            LabCardModel("Severance", "S2 · E4 · Woe's Hollow", null, runtime = "52m", progress = .4f, note = "31m left", placeholder = Color(0xFF1B3A4F)),
            LabCardModel("Oppenheimer", "2023 · Movie", null, "8.3", 93, "3h", progress = .7f, note = "54m left", placeholder = Color(0xFF4A2C1A)),
        )
    val posters =
        listOf(
            LabCardModel("The Green Mile", "1999 · Movie", null, "8.6", 79, "3h 9m", watched = true, placeholder = Color(0xFF2E4A3A)),
            LabCardModel("Dune: Part Two", "2024 · Movie", null, "8.5", 92, "2h 46m", placeholder = Color(0xFF6B4A22)),
            LabCardModel("Hunter x Hunter", "2011 · Series · 3 seasons", null, "9.0", null, "~23m/ep", unwatchedCount = 12, placeholder = Color(0xFF2B3F6B)),
            LabCardModel("Severance", "2022 · Series · 2 seasons", null, "8.7", 96, "~50m/ep", favorite = true, sourceLabel = "Apple TV+", placeholder = Color(0xFF1B3A4F)),
            LabCardModel("Night of the Living Dead", "1968 · Movie", null, "7.8", 95, "1h 36m", placeholder = Color(0xFF3A3A3A)),
            LabCardModel("Big Buck Bunny", "2008 · Movie", null, "6.4", null, "10m", placeholder = Color(0xFF3F6B2B)),
        )

    @Composable
    fun RowTitle(
        title: String,
        sub: String? = null,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.padding(start = LabDimens.pagePadding, top = 14.dp, bottom = 8.dp),
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LabColors.Text)
            sub?.let { Text(it, fontSize = 13.sp, color = LabColors.TextMuted) }
        }
    }

    @Composable
    fun HomeRows() {
        Column {
            RowTitle("Continue watching", "Across your library")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(horizontal = LabDimens.pagePadding)) {
                continueWatching.forEach {
                    LabPosterCard(it, {}, {}, width = LabDimens.wideWidth * .8f, height = LabDimens.wideHeight * .8f)
                }
            }
            RowTitle("Ready to watch now")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(horizontal = LabDimens.pagePadding)) {
                posters.forEach { LabPosterCard(it, {}, {}, width = 120.dp, height = 180.dp) }
            }
        }
    }
}
