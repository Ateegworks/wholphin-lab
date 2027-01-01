package com.github.damontecres.wholphin.ui.lab

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.FontAwesome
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

/**
 * Sahra chip: glass by default, gold when it is on, cream when focused.
 * Used for filters, library tabs and quick switches.
 */
@Composable
fun LabChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    opensList: Boolean = false,
    @StringRes iconStringRes: Int? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (active) LabColors.Accent.copy(alpha = .2f) else LabColors.Glass,
                contentColor = if (active) LabColors.AccentSoft else LabColors.Text,
                focusedContainerColor = LabColors.Focus,
                focusedContentColor = LabColors.OnFocus,
                pressedContainerColor = LabColors.Focus,
                pressedContentColor = LabColors.OnFocus,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.height(32.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxHeight().padding(horizontal = 15.dp),
        ) {
            if (iconStringRes != null) {
                Text(text = stringResource(iconStringRes), fontFamily = FontAwesome, fontSize = 12.sp)
            }
            Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (opensList) {
                val color = LocalContentColor.current
                Canvas(Modifier.size(width = 9.dp, height = 5.dp)) {
                    val stroke = 1.8.dp.toPx()
                    drawLine(color, Offset(0f, 0f), Offset(size.width / 2, size.height), stroke, StrokeCap.Round)
                    drawLine(color, Offset(size.width / 2, size.height), Offset(size.width, 0f), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

/** One line of chips that slides sideways when it is longer than the screen. */
@Composable
fun LabChipRow(
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    LabEdgeScroll {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.focusRestorer().focusGroup(),
            content = content,
        )
    }
}

@Composable
fun LabPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
) = LabChip(text = text, onClick = onClick, modifier = modifier, active = !outlined)

/**
 * Filters as direct buttons ("Genres", "Era (from)", "Rating"...), each one
 * opens its list. Active ones are gold; "Reset" appears when any filter is on.
 */
@Composable
fun LabFilterChips(
    labels: List<String>,
    active: List<Boolean>,
    onClick: (Int) -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LabChipRow(modifier) {
        itemsIndexed(labels) { i, label ->
            LabChip(text = label, active = active.getOrElse(i) { false }, opensList = true, onClick = { onClick(i) })
        }
        if (onClear != null) {
            item { LabChip(text = stringResource(R.string.reset), onClick = onClear) }
        }
    }
}
