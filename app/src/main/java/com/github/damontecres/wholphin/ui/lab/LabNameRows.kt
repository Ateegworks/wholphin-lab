package com.github.damontecres.wholphin.ui.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.DiscoverPersonRow
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.components.SearchEditTextBox
import com.github.damontecres.wholphin.ui.nav.Destination

/** Search field that opens the TV's own keyboard on OK. */
@Composable
fun LabSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var typing by remember { mutableStateOf(false) }
    // While typing, Back only closes the keyboard
    BackHandler(typing) {
        typing = false
        keyboard?.hide()
    }
    SearchEditTextBox(
        value = value,
        onValueChange = {
            typing = true
            onValueChange(it)
        },
        onSearchClick = {
            typing = false
            keyboard?.hide()
            onSearch()
        },
        readOnly = !typing,
        height = 40.dp,
        placeholder = { Text(text = stringResource(R.string.lab_search_hint), color = LabColors.TextMuted, maxLines = 1) },
        modifier =
            modifier
                .width(460.dp)
                .onFocusChanged { if (!it.isFocused) typing = false }
                .onPreviewKeyEvent { event ->
                    val ok = event.key == Key.DirectionCenter || event.key == Key.Enter
                    if (event.type == KeyEventType.KeyUp && ok && !typing) {
                        typing = true
                        keyboard?.show()
                        true
                    } else {
                        false
                    }
                },
    )
}

/** What a name search found: the person's or studio's titles in rows, and titles with that name. */
@Composable
fun LabNameRows(
    results: LabNameResults,
    onNavigate: (Destination) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val menu = rememberLabDiscoverMenu()
    val sections = remember(results) { results.sections() }
    // The first row of titles, then the row you were on, kept while a title page is open
    var focusRow by rememberSaveable(sections.hashCode()) {
        mutableIntStateOf(sections.indexOfFirst { it is LabNameSection.Titles }.coerceAtLeast(0))
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        sections.forEachIndexed { index, section ->
            val row =
                Modifier
                    .onFocusChanged { if (it.hasFocus) focusRow = index }
                    .focusGroup()
                    .then(if (index == focusRow) Modifier.focusRequester(focusRequester) else Modifier)
            when (section) {
                is LabNameSection.Header -> {
                    LabNameHeader(section, onNavigate, row)
                }

                is LabNameSection.People -> {
                    DiscoverPersonRow(people = section.people, onClick = { onNavigate(it.destination) }, modifier = row)
                }

                is LabNameSection.Titles -> {
                    ItemRow(
                        title = section.title,
                        items = section.items,
                        onClickItem = { _, item -> onNavigate(item.destination) },
                        onLongClickItem = { _, item -> menu.item = item },
                        cardContent = { _, item, cardModifier, onClick, onLongClick ->
                            DiscoverItemCard(item = item, onClick = onClick, onLongClick = onLongClick, modifier = cardModifier)
                        },
                        modifier = row.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

sealed interface LabNameSection {
    data class Header(
        val name: String,
        val role: String?,
        val imageUrl: String?,
        /** Button text to the page it opens */
        val links: List<Pair<String, Destination>>,
    ) : LabNameSection

    data class Titles(
        val title: String,
        val items: List<DiscoverItem>,
    ) : LabNameSection

    data class People(
        val people: List<DiscoverItem>,
    ) : LabNameSection
}

fun LabNameResults.sections(): List<LabNameSection> {
    val personSections =
        person?.let { found ->
            listOf(
                LabNameSection.Header(
                    name = found.person.title.orEmpty(),
                    role = found.role,
                    imageUrl = found.person.posterUrl,
                    links = listOf("See all" to Destination.DiscoveredItem(found.person)),
                ),
            ) + found.rows.map { (title, items) -> LabNameSection.Titles(title, items) }
        }.orEmpty()
    val studioSections =
        studio?.let { found ->
            val name = found.studio.name
            buildList {
                add(
                    LabNameSection.Header(
                        name = name,
                        role = if (found.films.isEmpty()) "Network" else "Studio",
                        imageUrl = null,
                        links =
                            listOfNotNull(
                                ("All films" to found.studio.destination(SeerrItemType.MOVIE)).takeIf { found.films.isNotEmpty() },
                                ("All series" to found.studio.destination(SeerrItemType.TV)).takeIf { found.series.isNotEmpty() },
                            ),
                    ),
                )
                if (found.films.isNotEmpty()) add(LabNameSection.Titles("Films from $name", found.films))
                if (found.series.isNotEmpty()) add(LabNameSection.Titles("Series from $name", found.series))
            }
        }.orEmpty()
    val names = if (studioFirst) studioSections + personSections else personSections + studioSections
    val others = if (people.isEmpty()) emptyList() else listOf(LabNameSection.People(people))
    val titleSection = if (titles.isEmpty()) emptyList() else listOf(LabNameSection.Titles(if (hasNames) "Titles with this name" else "Results", titles))
    return if (namesFirst) names + titleSection + others else titleSection + names + others
}

@Composable
private fun LabNameHeader(
    header: LabNameSection.Header,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.padding(start = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(46.dp).clip(CircleShape).background(LabColors.ProfileBlue),
        ) {
            val initials = header.name.split(' ').filter { it.isNotEmpty() }.let { words -> if (words.size == 1) words[0].take(3) else words.take(2).joinToString("") { it.take(1) } }
            Text(text = initials.uppercase(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = LabColors.Text)
            if (header.imageUrl != null) {
                AsyncImage(model = header.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(modifier = Modifier.padding(end = 10.dp)) {
            Text(text = header.name, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = LabColors.Text, maxLines = 1)
            header.role?.let { Text(text = it, fontSize = 13.sp, lineHeight = 17.sp, color = LabColors.TextSoft, maxLines = 1) }
        }
        header.links.forEach { (text, destination) -> LabChip(text = text, onClick = { onNavigate(destination) }) }
    }
}
