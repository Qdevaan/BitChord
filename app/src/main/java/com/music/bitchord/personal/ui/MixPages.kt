package com.music.bitchord.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.personal.MixBuilder
import com.music.bitchord.personal.MixRequest
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** A playlist from a sentence, or from a mood, a length and how new it should be. */
@Composable
internal fun MixPage(actions: PersonalActions, contentPadding: PaddingValues) {
    var sentence by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf<String?>(null) }
    var minutes by remember { mutableFloatStateOf(MixRequest.DEFAULT_MINUTES.toFloat()) }
    var familiar by remember { mutableFloatStateOf(0.5f) }
    var mix by remember { mutableStateOf<List<Song>?>(null) }
    var name by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf<Job?>(null) }
    var fine by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val moods = stringArrayResource(R.array.personal_mix_moods).toList()
    val untitled = stringResource(R.string.personal_mix)

    fun make() {
        focus.clearFocus()
        making?.cancel()
        saved = false
        mix = null
        val asked = sentence.trim()
        val chosen = mood
        name = asked.ifEmpty { chosen ?: untitled }.replaceFirstChar { it.uppercase() }.take(60)
        making = scope.launch {
            val request = if (asked.isEmpty()) {
                MixRequest(minutes = minutes.roundToInt(), familiar = familiar, words = chosen.orEmpty().lowercase(Locale.ROOT))
            } else {
                val artists = ListeningStats.songHistory().map { ListeningStats.primaryArtist(it.song.artist) ?: it.song.artist }
                withContext(Dispatchers.Default) { MixRequest.parse(asked, artists.toSet()) }
            }
            mix = MixBuilder.build(request)
            making = null
        }
    }

    PersonalList(contentPadding) {
        item(key = "ask") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(sentence, stringResource(R.string.personal_mix_ask), onDone = ::make) { sentence = it.take(200) }
                Note(stringResource(R.string.personal_mix_ask_subtitle))
            }
        }
        if (sentence.isBlank()) {
            item(key = "pick") {
                Card(stringResource(R.string.personal_mix_or_pick)) {
                    Pills(moods, { it }, { it == mood }, Modifier.padding(16.dp)) { mood = if (mood == it) null else it }
                    if (fine) {
                        ValueSlider(
                            title = stringResource(R.string.personal_mix_length),
                            value = minutes,
                            range = 15f..240f,
                            steps = 14,
                            label = length(minutes.roundToInt()),
                        ) { minutes = it }
                        ValueSlider(
                            title = stringResource(R.string.personal_mix_familiar),
                            value = familiar,
                            range = 0f..1f,
                            steps = 9,
                            label = stringResource(
                                when {
                                    familiar < 0.25f -> R.string.personal_mix_new
                                    familiar > 0.75f -> R.string.personal_mix_known
                                    else -> R.string.personal_mix_both
                                },
                            ),
                        ) { familiar = it }
                    }
                    FineTune(fine) { fine = it }
                }
            }
        }
        item(key = "make") {
            if (making == null) {
                BigButton(
                    stringResource(if (mix == null) R.string.personal_mix_make else R.string.personal_mix_again),
                    Modifier.fillMaxWidth(),
                    icon = SfIcons.AutoAwesome,
                    quiet = mix != null,
                    onClick = ::make,
                )
            } else {
                CircularProgressIndicator(color = coverAccent())
            }
        }
        if (fine) item(key = "voice") {
            val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
            Card {
                ToggleRow(stringResource(R.string.personal_dj), stringResource(R.string.personal_dj_subtitle), prefs.djVoice) { on ->
                    Personal.editPrefs { it.copy(djVoice = on) }
                }
            }
        }
        val made = mix ?: return@PersonalList
        if (made.isEmpty()) {
            item(key = "nothing") { Note(stringResource(R.string.personal_mix_nothing)) }
            return@PersonalList
        }
        item(key = "made") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(count(made.size) + " · " + length((made.sumOf { it.durationMillis() } / 60_000).toInt()))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(stringResource(R.string.play), Modifier.weight(1f), icon = SfIcons.Play) { actions.play(made, 0, name) }
                    BigButton(
                        stringResource(if (saved) R.string.personal_saved else R.string.personal_save),
                        Modifier.weight(1f),
                        icon = if (saved) SfIcons.Check else SfIcons.Add,
                        quiet = true,
                    ) {
                        if (!saved) {
                            saved = true
                            LocalPlaylistStore.savePlaylist(name, made)
                        }
                    }
                }
            }
        }
        itemsIndexed(made, key = { _, song -> "song:" + song.videoId }) { index, song ->
            ArtRow(song.thumbnailUrl, song.title, song.artist, onLongClick = { actions.songMenu(song) }) {
                actions.play(made, index, name)
            }
        }
    }
}

@Composable
internal fun length(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.personal_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.personal_hours, minutes / 60)
    else -> stringResource(R.string.personal_hours_minutes, minutes / 60, minutes % 60)
}

/** What may be played and suggested: genres, explicit songs, and everything told to stay away. */
@Composable
internal fun TastePage(actions: PersonalActions, contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val book by PersonalStores.songBook.state.collectAsStateWithLifecycle()
    val privately by Personal.privateSession.collectAsStateWithLifecycle()
    val genres by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.Default) {
            ListeningStats.songHistory()
                .groupBy { ListeningStats.primaryArtist(it.song.artist) ?: it.song.artist }
                .flatMap { (artist, songs) -> ArtistFacts.genresFor(artist).map { it to songs.sumOf { s -> s.ms } } }
                .groupBy({ it.first }, { it.second })
                .entries.sortedByDescending { it.value.sum() }
                .map { it.key }
                .take(MAX_GENRES)
        }
    }
    val now = System.currentTimeMillis()
    val never = book.notes.values.filter { it.never }.sortedByDescending { it.changed }
    val snoozed = book.notes.values.filter { !it.never && it.snoozedUntil > now }.sortedBy { it.snoozedUntil }
    val untaught = book.notes.values.filter { it.untaught }.sortedByDescending { it.changed }
    PersonalList(contentPadding) {
        item(key = "rules") {
            Card {
                ToggleRow(
                    stringResource(R.string.personal_private),
                    stringResource(R.string.personal_private_subtitle),
                    privately,
                ) { Personal.privateSession.value = it }
                ToggleRow(
                    stringResource(R.string.personal_hide_explicit),
                    stringResource(R.string.personal_hide_explicit_subtitle),
                    prefs.hideExplicit,
                ) { on -> Personal.editPrefs { it.copy(hideExplicit = on) } }
                ToggleRow(
                    stringResource(R.string.personal_smart_shuffle),
                    stringResource(R.string.personal_smart_shuffle_subtitle),
                    prefs.smartShuffle,
                ) { on -> Personal.editPrefs { it.copy(smartShuffle = on) } }
            }
        }
        // A genre switched off stays in the list even once nothing by it is played.
        val shown = (genres + prefs.mutedGenres.map { it.replaceFirstChar(Char::uppercase) }).distinctBy { it.lowercase(Locale.ROOT) }
        if (shown.isNotEmpty()) {
            item(key = "genres") {
                Card(stringResource(R.string.personal_genres)) {
                    Note(stringResource(R.string.personal_genres_subtitle), Modifier.padding(start = 10.dp, end = 10.dp, top = 14.dp))
                    Pills(
                        shown,
                        { it },
                        { it.lowercase(Locale.ROOT) !in prefs.mutedGenres },
                        Modifier.padding(16.dp),
                    ) { genre ->
                        val key = genre.lowercase(Locale.ROOT)
                        Personal.editPrefs {
                            it.copy(mutedGenres = if (key in it.mutedGenres) it.mutedGenres - key else it.mutedGenres + key)
                        }
                    }
                }
            }
        }
        if (book.blockedArtists.isNotEmpty()) {
            item(key = "artists") {
                Card(stringResource(R.string.personal_blocked_artists)) {
                    book.blockedArtists.values.sorted().forEach { artist ->
                        LinkRow(artist, icon = SfIcons.Artist, value = stringResource(R.string.personal_allow), chevron = false) {
                            PersonalStores.songBook.update { it.withArtistBlocked(artist, false) }
                        }
                    }
                }
            }
        }
        listOf(
            Triple("never", R.string.personal_blocked_songs, never),
            Triple("snoozed", R.string.personal_snoozed, snoozed),
            Triple("untaught", R.string.personal_untaught_songs, untaught),
        ).forEach { (key, title, notes) ->
            if (notes.isEmpty()) return@forEach
            item(key = key) {
                Card(stringResource(title)) {
                    notes.forEach { note ->
                        ArtRow(
                            art = note.art,
                            title = note.title,
                            subtitle = if (key == "snoozed") {
                                stringResource(
                                    R.string.personal_snoozed_until,
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.snoozedUntil)),
                                )
                            } else {
                                note.artist
                            },
                        ) { PersonalSheets.open(PersonalSheetKind.AboutSong(note.toSong())) }
                    }
                }
            }
        }
        if (never.isEmpty() && snoozed.isEmpty() && book.blockedArtists.isEmpty()) {
            item(key = "none") { Note(stringResource(R.string.personal_blocked_none)) }
        }
    }
}

private const val MAX_GENRES = 40
