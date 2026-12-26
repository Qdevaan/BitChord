package com.music.bitchord.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.PlaylistCard
import com.music.bitchord.personal.SmartOrder
import com.music.bitchord.personal.SmartPlaylists
import com.music.bitchord.personal.SmartRule
import com.music.bitchord.personal.findDuplicates
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal fun newId(): String = System.currentTimeMillis().toString(36)

/** Which folder a playlist is in, and a way to make another. */
@Composable
internal fun FolderSheet(browseId: String, card: PlaylistCard, onDismiss: () -> Unit) {
    val state by PersonalStores.folders.state.collectAsStateWithLifecycle()
    val here = state.folderOf(browseId)
    PersonalSheet(stringResource(R.string.personal_put_in_folder), card.title, onDismiss) {
        if (state.folders.isNotEmpty()) {
            Card {
                state.folders.forEach { folder ->
                    LinkRow(
                        title = folder.name,
                        icon = if (folder.id == here?.id) SfIcons.Check else SfIcons.Folder,
                        chevron = false,
                    ) {
                        PersonalStores.folders.update { it.placed(browseId, folder.id, card) }
                        onDismiss()
                    }
                }
                if (here != null) {
                    LinkRow(stringResource(R.string.personal_out_of_folder), icon = SfIcons.Close, chevron = false) {
                        PersonalStores.folders.update { it.placed(browseId, null, card) }
                        onDismiss()
                    }
                }
            }
        }
        var name by remember { mutableStateOf("") }
        val create = {
            if (name.isNotBlank()) {
                val id = newId()
                PersonalStores.folders.update { it.created(id, name).placed(browseId, id, card) }
                onDismiss()
            }
        }
        Field(name, stringResource(R.string.personal_new_folder), onDone = create) { name = it }
        BigButton(stringResource(R.string.personal_create), Modifier.fillMaxWidth(), onClick = create)
    }
}

/** Finds the songs a playlist holds twice, and takes the extra ones out when told to. */
@Composable
internal fun DuplicatesSheet(browseId: String, title: String, actions: PersonalActions, onDismiss: () -> Unit) {
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var removed by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(browseId) {
        val local = OfflinePlaylists.get(browseId)?.songs ?: LocalPlaylistStore.getPlaylist(browseId)?.songs
        songs = local ?: YtMusicRepository.playlistEntries(browseId).getOrElse {
            failed = true
            emptyList()
        }
    }
    val list = songs
    val groups = remember(list) { list?.let(::findDuplicates).orEmpty() }
    val extras = remember(groups) { groups.flatMap { it.extras } }
    PersonalSheet(stringResource(R.string.personal_duplicates), title, onDismiss) {
        when {
            list == null -> CircularProgressIndicator(color = coverAccent())
            failed -> Note(stringResource(R.string.personal_duplicates_failed))
            removed > 0 -> Note(pluralStringResource(R.plurals.personal_duplicates_removed, removed, removed))
            groups.isEmpty() -> Note(stringResource(R.string.personal_duplicates_none))
            else -> {
                Note(stringResource(R.string.personal_duplicates_found))
                Card {
                    groups.take(MAX_SHOWN).forEach { group ->
                        val kept = list[group.keep]
                        LinkRow(
                            title = kept.title,
                            subtitle = kept.artist,
                            value = "×" + (group.extras.size + 1),
                            onClick = null,
                        )
                    }
                }
                BigButton(
                    text = pluralStringResource(R.plurals.personal_duplicates_remove, extras.size, extras.size),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (working) return@BigButton
                    working = true
                    scope.launch {
                        val gone = extras.map { list[it] }
                        val done = removeCopies(browseId, list, extras.toSet(), gone)
                        working = false
                        if (done) {
                            removed = gone.size
                            actions.reloadList(browseId)
                        } else {
                            failed = true
                        }
                    }
                }
            }
        }
    }
}

private suspend fun removeCopies(browseId: String, all: List<Song>, places: Set<Int>, gone: List<Song>): Boolean {
    val imported = LocalPlaylistStore.getPlaylist(browseId)
    return when {
        OfflinePlaylists.get(browseId) != null -> {
            // Held by file, so a copy is never the same row twice.
            gone.forEach { OfflinePlaylists.remove(browseId, it) }
            true
        }
        imported != null -> {
            LocalPlaylistStore.replaceSongs(imported.id, all.filterIndexed { index, _ -> index !in places })
            true
        }
        else -> gone.mapNotNull { song -> song.setVideoId?.let { it to song.videoId } }
            .chunked(REMOVE_AT_ONCE)
            .all { YtMusicRepository.removeFromPlaylist(browseId.removePrefix("VL"), it).isSuccess }
    }
}

private const val MAX_SHOWN = 100
private const val REMOVE_AT_ONCE = 50

/** Makes or changes a self-filling playlist. */
@Composable
internal fun RuleSheet(editing: SmartRule?, actions: PersonalActions, onDismiss: () -> Unit) {
    var rule by remember { mutableStateOf(editing ?: SmartRule(id = newId(), name = "")) }
    val book by PersonalStores.songBook.state.collectAsStateWithLifecycle()
    PersonalSheet(
        title = stringResource(if (editing == null) R.string.personal_smart_new else R.string.personal_smart_edit),
        subtitle = stringResource(R.string.personal_smart_new_subtitle),
        onDismiss = onDismiss,
    ) {
        Field(rule.name, stringResource(R.string.personal_name)) { rule = rule.copy(name = it.take(60)) }
        Card(stringResource(R.string.personal_smart_songs)) {
            ValueSlider(
                title = stringResource(R.string.personal_smart_rating),
                value = rule.minRating.toFloat(),
                range = 0f..5f,
                steps = 4,
                label = if (rule.minRating == 0) {
                    stringResource(R.string.personal_any)
                } else {
                    pluralStringResource(R.plurals.personal_stars, rule.minRating, rule.minRating)
                },
            ) { rule = rule.copy(minRating = it.roundToInt()) }
            ValueSlider(
                title = stringResource(R.string.personal_smart_plays),
                value = rule.minPlays.toFloat(),
                range = 0f..50f,
                label = if (rule.minPlays == 0) stringResource(R.string.personal_any) else rule.minPlays.toString() + "+",
            ) { rule = rule.copy(minPlays = it.roundToInt()) }
            DaySlider(R.string.personal_smart_heard, rule.heardWithinDays) { rule = rule.copy(heardWithinDays = it) }
            DaySlider(R.string.personal_smart_rested, rule.restedDays) { rule = rule.copy(restedDays = it) }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(rule.artist, stringResource(R.string.personal_smart_artist)) { rule = rule.copy(artist = it) }
                if (book.tags.isNotEmpty()) {
                    Pills(book.tags, { it }, { it == rule.tag }) { tag ->
                        rule = rule.copy(tag = if (rule.tag == tag) null else tag)
                    }
                }
            }
        }
        Card(stringResource(R.string.personal_smart_order)) {
            Pills(
                options = SmartOrder.entries,
                label = { stringResource(it.label) },
                selected = { it == rule.order },
                modifier = Modifier.padding(16.dp),
            ) { rule = rule.copy(order = it) }
        }
        val untitled = stringResource(R.string.personal_smart_untitled)
        BigButton(stringResource(R.string.personal_save), Modifier.fillMaxWidth()) {
            val saved = rule.copy(name = rule.name.trim().ifEmpty { untitled })
            PersonalStores.smart.update { state ->
                state.copy(
                    rules = if (state.rules.any { it.id == saved.id }) {
                        state.rules.map { if (it.id == saved.id) saved else it }
                    } else {
                        state.rules + saved
                    },
                )
            }
            onDismiss()
            if (editing == null) actions.openList(SmartPlaylists.browseId(saved), saved.name)
        }
        if (editing != null) {
            LinkRow(stringResource(R.string.personal_smart_delete), icon = SfIcons.Trash, chevron = false, danger = true) {
                PersonalStores.smart.update { state -> state.copy(rules = state.rules.filterNot { it.id == editing.id }) }
                onDismiss()
            }
        }
    }
}

/** Days that matter at the short end more than at the long one, so the slider picks from a list. */
@Composable
private fun DaySlider(title: Int, days: Int, onChange: (Int) -> Unit) {
    val at = DAY_STEPS.indexOfLast { it <= days }.coerceAtLeast(0)
    ValueSlider(
        title = stringResource(title),
        value = at.toFloat(),
        range = 0f..DAY_STEPS.lastIndex.toFloat(),
        steps = DAY_STEPS.size - 2,
        label = if (days == 0) stringResource(R.string.personal_any) else pluralStringResource(R.plurals.personal_days, days, days),
    ) { onChange(DAY_STEPS[it.roundToInt().coerceIn(DAY_STEPS.indices)]) }
}

private val DAY_STEPS = listOf(0, 1, 3, 7, 14, 30, 60, 90, 180, 365)

internal val SmartOrder.label: Int
    get() = when (this) {
        SmartOrder.MOST_PLAYED -> R.string.personal_order_most
        SmartOrder.RECENT -> R.string.personal_order_recent
        SmartOrder.OLDEST -> R.string.personal_order_oldest
        SmartOrder.RATING -> R.string.personal_order_rating
        SmartOrder.SHUFFLED -> R.string.personal_order_shuffled
    }
