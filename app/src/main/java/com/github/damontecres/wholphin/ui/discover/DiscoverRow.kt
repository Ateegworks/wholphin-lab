package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.lab.LabDimens
import com.github.damontecres.wholphin.ui.lab.LabEdgeScroll
import com.github.damontecres.wholphin.ui.lab.LabRanked
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.cards.ViewMoreCard
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState

@Composable
fun DiscoverRow(
    row: DiscoverRowData,
    onClickItem: (Int, DiscoverItem) -> Unit,
    onLongClickItem: (Int, DiscoverItem) -> Unit,
    onCardFocus: (Int) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    enableViewMore: Boolean = false,
    onClickViewMore: () -> Unit = {},
    ranked: Boolean = false,
) {
    when (val state = row.items) {
        is DataLoadingState.Error -> {
            ErrorMessage(state.message, state.exception, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier,
            ) {
                Text(
                    text = row.title.getString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.loading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        is DataLoadingState.Success<List<DiscoverItem>> -> {
            DiscoverItemRow(
                title = row.title.getString(),
                items = state.data,
                onClickItem = onClickItem,
                onLongClickItem = onLongClickItem,
                onCardFocus = onCardFocus,
                enableViewMore = enableViewMore,
                onClickViewMore = onClickViewMore,
                ranked = ranked,
                modifier = modifier.focusRequester(focusRequester),
            )
        }
    }
}

@Composable
fun DiscoverItemRow(
    title: String,
    items: List<DiscoverItem?>,
    onClickItem: (Int, DiscoverItem) -> Unit,
    onLongClickItem: (Int, DiscoverItem) -> Unit,
    onCardFocus: (Int) -> Unit,
    enableViewMore: Boolean,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = LabDimens.cardGap,
    onClickViewMore: () -> Unit = {},
    ranked: Boolean = false,
) {
    val state = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val focusRequester = remember { FocusRequester() }
    var position by rememberInt()

    val currentOnClickItem by rememberUpdatedState(onClickItem)
    val labMenu = com.github.damontecres.wholphin.ui.lab.rememberLabDiscoverMenu()
    val callerOnLongClickItem by rememberUpdatedState(onLongClickItem)
    val currentOnLongClickItem: (Int, DiscoverItem) -> Unit = { i, it ->
        callerOnLongClickItem(i, it)
        labMenu.item = it
    }
    val currentOnCardFocus by rememberUpdatedState(onCardFocus)

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier.focusProperties {
                onEnter = {
                    focusRequester.tryRequestFocus()
                }
            },
    ) {
        ItemRowTitle(title)

        LabEdgeScroll {
            LazyRow(
                state = state,
                horizontalArrangement = Arrangement.spacedBy(horizontalPadding),
                contentPadding = PaddingValues(start = 8.dp, end = 24.dp, top = 5.dp, bottom = 5.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusGroup()
                        .focusRestorer(firstFocus)
                        .focusRequester(focusRequester),
            ) {
                itemsIndexed(items) { index, item ->
                    val cardModifier =
                        remember(index, position) {
                            if (index == position) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            }.onFocusChanged {
                                if (it.hasFocus) {
                                    currentOnCardFocus.invoke(index)
                                }
                            }
                        }

                    val onClick =
                        remember(index, item) {
                            {
                                position = index
                                if (item != null) currentOnClickItem(index, item)
                            }
                        }

                    val onLongClick =
                        remember(index, item) {
                            {
                                position = index
                                if (item != null) currentOnLongClickItem(index, item)
                            }
                        }

                    val card: @Composable (Modifier) -> Unit = { itemModifier ->
                        DiscoverItemCard(
                            item = item,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            showOverlay = true,
                            width = LabDimens.posterWidth,
                            modifier = itemModifier,
                        )
                    }
                    if (ranked) {
                        LabRanked(rank = index + 1) { focusModifier -> card(cardModifier.then(focusModifier)) }
                    } else {
                        card(cardModifier)
                    }
                }
                if (enableViewMore) {
                    item {
                        ViewMoreCard(
                            onClick =
                                remember {
                                    {
                                        position = items.size
                                        onClickViewMore.invoke()
                                    }
                                },
                            onLongClick = {},
                            size = DpSize(LabDimens.posterWidth, LabDimens.posterHeight),
                            modifier =
                                Modifier
                                    .ifElse(items.size == position, Modifier.focusRequester(firstFocus))
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            currentOnCardFocus.invoke(items.size)
                                        }
                                    },
                        )
                    }
                }
            }
        }
    }
}
