package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.filter.CommunityRatingFilter
import com.github.damontecres.wholphin.data.filter.FavoriteFilter
import com.github.damontecres.wholphin.data.filter.ItemFilterBy
import com.github.damontecres.wholphin.data.filter.PlayedFilter
import com.github.damontecres.wholphin.data.model.GetItemsFilter

/**
 * Wholphin Lab: removable pills for every active library filter, next to the
 * Filters button, plus "Clear all". Pressing a pill removes that filter.
 */
@Composable
fun LabActiveFilterPills(
    filterOptions: List<ItemFilterBy<*>>,
    current: GetItemsFilter,
    onFilterChange: (GetItemsFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active =
        filterOptions.mapNotNull { option ->
            val value = option.get(current) ?: return@mapNotNull null
            if (value is Collection<*> && value.isEmpty()) return@mapNotNull null
            option to value
        }
    if (active.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        active.forEach { (option, value) ->
            val name = stringResource(option.stringRes)
            val label =
                when {
                    option == PlayedFilter -> if (value == true) "Watched" else "Unwatched"
                    option == FavoriteFilter -> if (value == true) "Favorites" else "Not favorites"
                    option == CommunityRatingFilter -> "Rating ${value}+"
                    value is Collection<*> && value.size == 1 && value.first() !is java.util.UUID -> "$name: ${value.first()}"
                    value is Collection<*> -> "$name (${value.size})"
                    else -> "$name: $value"
                }
            LabPill(text = "$label  ✕", onClick = {
                @Suppress("UNCHECKED_CAST")
                onFilterChange((option as ItemFilterBy<Any>).set(null, current))
            })
        }
        if (active.size > 1) {
            LabPill(text = "Clear all", outlined = true, onClick = {
                var f = current
                active.forEach { (option, _) ->
                    @Suppress("UNCHECKED_CAST")
                    f = (option as ItemFilterBy<Any>).set(null, f)
                }
                onFilterChange(f)
            })
        }
    }
}

@Composable
fun LabPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (outlined) Color.Transparent else Color(0x29F2B544),
                contentColor = if (outlined) LabColors.TextSoft else LabColors.Accent,
                focusedContainerColor = LabColors.Accent,
                focusedContentColor = LabColors.OnAccent,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        modifier = modifier,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

/**
 * Wholphin Lab: filters as direct buttons ("Genres", "Era (from)", "Rating"...).
 * Active ones are filled; "Clear" appears when any filter is on.
 */
@Composable
fun LabFilterChips(
    labels: List<String>,
    active: List<Boolean>,
    onClick: (Int) -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        modifier = modifier,
    ) {
        labels.forEachIndexed { i, label ->
            val on = active.getOrElse(i) { false }
            LabPill(text = if (on) "$label ✓" else label, onClick = { onClick(i) }, outlined = !on)
        }
        if (onClear != null) {
            LabPill(text = "Clear", onClick = onClear, outlined = true)
        }
    }
}
