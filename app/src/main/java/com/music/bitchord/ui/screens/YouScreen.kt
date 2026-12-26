package com.music.bitchord.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ListeningWeek
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.ui.length
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.replay.ReplayStoryPage
import com.music.bitchord.ui.theme.coverAccent
import java.time.format.TextStyle
import java.util.Locale

/**
 * One of the You page's tiles: a page of the app that is about the listener
 * rather than the music. [key] names it for good, whatever it is called on
 * screen: it is what is remembered of a tile kept at the front.
 */
data class YouTile(val key: String, val icon: ImageVector, val title: String, val onClick: () -> Unit)

data class YouGroup(val title: String, val tiles: List<YouTile>)

/**
 * The fourth tab: who is listening, how much, and the pages that belong to
 * them. These were spread over the Library, the account photo and Settings.
 */
@Composable
fun YouScreen(
    account: Account?,
    signedIn: Boolean,
    onAccount: () -> Unit,
    onOpenReplay: (ReplayStoryPage) -> Unit,
    tiles: List<YouGroup>,
    onSettings: () -> Unit,
    listState: LazyListState,
    contentPadding: PaddingValues,
) {
    var week by remember { mutableStateOf<ListeningWeek?>(null) }
    LaunchedEffect(Unit) { week = ListeningStats.week() }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val front = prefs.youTiles
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.personal_you),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
            )
        }
        item(key = "account") { AccountRow(account, signedIn, onAccount) }
        item(key = "week") { WeekCard(week) { onOpenReplay(ReplayStoryPage.INTRO) } }
        item(key = "tiles") {
            Column(
                verticalArrangement = Arrangement.spacedBy(TILE_GAP),
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
            ) {
                val all = tiles.flatMap { it.tiles }
                Column(Modifier.clip(CARD_SHAPE).background(MaterialTheme.colorScheme.surface)) {
                    front.mapNotNull { key -> all.firstOrNull { it.key == key } }.forEach { PageRow(it) }
                    PageRow(
                        YouTile("all", SfIcons.Apps, stringResource(if (showAll) R.string.personal_you_less else R.string.personal_you_more)) {
                            showAll = !showAll
                        },
                    )
                    PageRow(YouTile("settings", SfIcons.Settings, stringResource(R.string.settings), onSettings))
                }
                if (showAll) {
                    Text(
                        stringResource(R.string.personal_you_pin),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    tiles.forEach { group -> EveryPage(group, front) }
                }
            }
        }
    }
}

@Composable
private fun AccountRow(account: Account?, signedIn: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Icon(
                SfIcons.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
            account?.thumbnailUrl?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = account?.name ?: stringResource(if (signedIn) R.string.personal_you else R.string.sign_in),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(if (signedIn) R.string.personal_signed_in else R.string.personal_signed_out),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            BitChordIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Seven bars, one a day. Tapping one puts that day's time in the heading,
 * which otherwise says what they come to together; the card opens Replay.
 */
@Composable
private fun WeekCard(week: ListeningWeek?, onOpenReplay: () -> Unit) {
    var picked by remember { mutableStateOf<Int?>(null) }
    val locale = LocalConfiguration.current.locales.get(0) ?: Locale.getDefault()
    val total = week?.totalMs ?: 0L
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .clip(CARD_SHAPE)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpenReplay)
            .padding(20.dp),
    ) {
        val day = picked?.let { week?.days?.getOrNull(it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = day?.date?.dayOfWeek?.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                    ?: stringResource(R.string.personal_this_week),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val streak = week?.streak ?: 0
            if (streak > 1) {
                Text(
                    text = pluralStringResource(R.plurals.personal_streak, streak, streak),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Text(
            text = listeningTime(day?.ms ?: total),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 2.dp, bottom = 16.dp),
        )
        if (week != null && total == 0L) {
            Text(
                text = stringResource(R.string.personal_no_listening),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val most = week?.days?.maxOf { it.ms }?.coerceAtLeast(1L) ?: 1L
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val entry = week?.days?.getOrNull(index)
                val name = entry?.date?.dayOfWeek
                val time = listeningTime(entry?.ms ?: 0L)
                val description = name?.let {
                    stringResource(
                        R.string.personal_day_listening,
                        it.getDisplayName(TextStyle.FULL_STANDALONE, locale),
                        time,
                    )
                }.orEmpty()
                val selected = picked == index
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) { contentDescription = description }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { picked = if (selected) null else index },
                ) {
                    val share by animateFloatAsState((entry?.ms ?: 0L).toFloat() / most, label = "day")
                    Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.height(BAR_HEIGHT)) {
                        // An empty day keeps a stub on the line, so it reads as a day with nothing in it.
                        Box(
                            Modifier
                                .width(14.dp)
                                .heightIn(min = 3.dp)
                                .fillMaxHeight(share)
                                .clip(BAR_SHAPE)
                                .background(
                                    if (entry == null || entry.ms == 0L) {
                                        MaterialTheme.colorScheme.outline
                                    } else {
                                        coverAccent().copy(alpha = if (picked == null || selected) 1f else 0.4f)
                                    },
                                ),
                        )
                    }
                    Text(
                        text = name?.getDisplayName(TextStyle.NARROW_STANDALONE, locale).orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun listeningTime(ms: Long): String = length((ms / 60_000).toInt())

/** A page as a row of its card, with what [trailing] adds at its end. */
@Composable
private fun PageRow(tile: YouTile, trailing: @Composable () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = tile.onClick)
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 6.dp),
    ) {
        Icon(tile.icon, contentDescription = null, tint = coverAccent(), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            tile.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** A group of pages as rows, each with a pin that puts it on the front of the tab. */
@Composable
private fun EveryPage(group: YouGroup, front: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            group.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
        )
        Column(Modifier.clip(CARD_SHAPE).background(MaterialTheme.colorScheme.surface)) {
            group.tiles.forEach { tile ->
                val kept = tile.key in front
                PageRow(tile) {
                    Icon(
                        SfIcons.Pin,
                        contentDescription = stringResource(if (kept) R.string.personal_you_unpin_page else R.string.personal_you_pin_page, tile.title),
                        tint = if (kept) coverAccent() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                Personal.editPrefs { it.copy(youTiles = if (kept) it.youTiles - tile.key else it.youTiles + tile.key) }
                            }
                            .padding(18.dp)
                            .size(20.dp),
                    )
                }
            }
        }
    }
}

private val TILE_GAP = 10.dp
private val CARD_SHAPE = RoundedCornerShape(28.dp)
private val BAR_HEIGHT = 84.dp

/** Rounded where the bar ends, square where it stands. */
private val BAR_SHAPE = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)
