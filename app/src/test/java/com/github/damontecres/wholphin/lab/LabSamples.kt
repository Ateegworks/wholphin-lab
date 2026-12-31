package com.github.damontecres.wholphin.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.lab.LabCardModel
import com.github.damontecres.wholphin.ui.lab.LabDimens
import com.github.damontecres.wholphin.ui.lab.LabHeroModel
import com.github.damontecres.wholphin.ui.lab.LabIcons
import com.github.damontecres.wholphin.ui.lab.LabNavItem
import com.github.damontecres.wholphin.ui.lab.LabPosterCard
import com.github.damontecres.wholphin.ui.lab.LabRanked

object LabSamples {
    fun nav(selected: String) =
        listOf(
            "Search" to LabIcons.Search,
            "Home" to LabIcons.Home,
            "Discover" to LabIcons.Discover,
            "My list" to LabIcons.MyList,
            "Library" to LabIcons.Library,
            "Wake PC" to LabIcons.Power,
            "Settings" to LabIcons.Settings,
        ).map { (name, icon) -> LabNavItem(name, name, icon, name == selected) {} }

    val hero =
        LabHeroModel(
            title = "Severance",
            reason = "Because you watched Dark",
            rating = "8.7",
            critic = 96,
            meta = "2022   ~50m/ep   Series",
            overview = "Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives.",
        )

    val film =
        LabHeroModel(
            title = "The Green Mile",
            rating = "8.6",
            critic = 79,
            meta = "1999   3h 9m   R   Drama, Crime, Fantasy",
        )

    val watching =
        listOf(
            LabCardModel("Hunter x Hunter", null, null, runtime = null, progress = .4f, note = "S2 E14 · 12m left", placeholder = Color(0xFF1B3A4F)),
            LabCardModel("Oppenheimer", "2023", null, "8.3", 93, null, progress = .7f, note = "54m left", placeholder = Color(0xFF4A2C1A)),
        )
    val posters =
        listOf(
            LabCardModel("The Green Mile", "1999", null, "8.6", 79, "3h 9m", watched = true, placeholder = Color(0xFF2E4A3A)),
            LabCardModel("Dune: Part Two", "2024", null, "8.5", 92, "2h 46m", placeholder = Color(0xFF6B4A22)),
            LabCardModel("Hunter x Hunter", "2011", null, "9.0", null, "~23m/ep", unwatchedCount = 12, placeholder = Color(0xFF2B3F6B)),
            LabCardModel("The Lord of the Rings: The Return of the King", "2003", null, "9.0", 94, "3h 21m", ready = true, placeholder = Color(0xFF1B3A4F)),
            LabCardModel("كفرناحوم", "2018", null, "8.4", 90, "2h 6m", placeholder = Color(0xFF3A3A3A)),
            LabCardModel("Big Buck Bunny", "2008", null, "6.4", null, "10m", sourceLabel = "Requested", placeholder = Color(0xFF3F6B2B)),
            LabCardModel("Interstellar", "2014", null, "8.7", 73, "2h 49m", favorite = true, placeholder = Color(0xFF26304A)),
        )

    @Composable
    fun Cards(
        title: String,
        models: List<LabCardModel>,
        wide: Boolean = false,
        ranked: Boolean = false,
        firstModifier: Modifier = Modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ItemRowTitle(title)
            Row(
                horizontalArrangement = Arrangement.spacedBy(LabDimens.cardGap),
                modifier = Modifier.padding(start = 8.dp, top = 5.dp, bottom = 5.dp),
            ) {
                models.forEachIndexed { index, model ->
                    val height = if (wide) LabDimens.wideHeight else LabDimens.posterHeight
                    val width = if (wide) LabDimens.wideHeight * (16f / 9f) else LabDimens.posterWidth
                    val base = if (index == 0) firstModifier else Modifier
                    if (ranked) {
                        LabRanked(index + 1) { LabPosterCard(model, {}, {}, base.then(it), width = width, height = height) }
                    } else {
                        LabPosterCard(model, {}, {}, base, width = width, height = height)
                    }
                }
            }
        }
    }
}
