package com.music.bitchord.personal.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.Credits
import com.music.bitchord.personal.PlaylistFile
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.personal.RelatedSong
import com.music.bitchord.personal.ShortcutDoes
import com.music.bitchord.personal.ShortcutRequest
import com.music.bitchord.personal.Shortcuts
import com.music.bitchord.personal.SongCredits
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything a playlist or album can have done to it beyond being played. */
@Composable
internal fun ListSheet(sheet: PersonalSheetKind.AboutList, actions: PersonalActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = sheet.browseId
    val card = sheet.card
    var working by remember { mutableStateOf(false) }
    val saved = stringResource(R.string.personal_file_saved)
    val failed = stringResource(R.string.personal_file_failed)
    fun write(uri: android.net.Uri?, content: (List<Song>) -> String) {
        if (uri == null) return
        working = true
        scope.launch {
            val done = PlaylistSongs.load(id).mapCatching { songs ->
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(content(songs).toByteArray()) }
                }
            }
            working = false
            Toast.makeText(context, if (done.isSuccess) saved else failed, Toast.LENGTH_SHORT).show()
            if (done.isSuccess) onDismiss()
        }
    }
    val m3u = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        write(uri) { PlaylistFile.m3u(card.title, it) }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        write(uri) { PlaylistFile.csv(it) }
    }
    val name = card.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]+"""), " ").trim().ifEmpty { "playlist" }.take(80)

    PersonalSheet(card.title, card.subtitle, onDismiss) {
        Card {
            LinkRow(stringResource(R.string.personal_select), icon = SfIcons.Check) {
                actions.open(AppRoute.Personal(PersonalPage.SELECT, id))
                onDismiss()
            }
            if (sheet.isPlaylist) {
                LinkRow(stringResource(R.string.personal_put_in_folder), icon = SfIcons.Folder) {
                    PersonalSheets.open(PersonalSheetKind.Folder(id, card))
                }
            }
            // Only where the extra copies can be taken out.
            if (sheet.canEdit) {
                LinkRow(stringResource(R.string.personal_duplicates), icon = SfIcons.ContentCopy) {
                    PersonalSheets.open(PersonalSheetKind.Duplicates(id, card.title))
                }
            }
        }
        Card(stringResource(R.string.personal_home_screen)) {
            listOf(
                Triple(ShortcutDoes.PLAY, R.string.personal_pin_play, SfIcons.Play),
                Triple(ShortcutDoes.SHUFFLE, R.string.personal_pin_shuffle, SfIcons.Shuffle),
                Triple(ShortcutDoes.OPEN, R.string.personal_pin_open, SfIcons.Open),
            ).forEach { (does, label, icon) ->
                LinkRow(stringResource(label), icon = icon, chevron = false) {
                    // Outlives the sheet: the cover may take a moment to fetch.
                    PersonalSheets.scope.launch { Shortcuts.pin(context, ShortcutRequest(does, id, card.title), card.art) }
                    onDismiss()
                }
            }
        }
        Card(stringResource(R.string.personal_file_save)) {
            LinkRow(stringResource(R.string.personal_file_m3u), stringResource(R.string.personal_file_m3u_subtitle), SfIcons.FileDownload, chevron = false) {
                if (!working) m3u.launch("$name.m3u8")
            }
            LinkRow(stringResource(R.string.personal_file_csv), stringResource(R.string.personal_file_csv_subtitle), SfIcons.FileDownload, chevron = false) {
                if (!working) csv.launch("$name.csv")
            }
        }
        if (working) CircularProgressIndicator(color = coverAccent())
    }
}

/** Who made a song, and what it borrowed or lent. */
@Composable
internal fun CreditsSheet(song: Song, actions: PersonalActions, onDismiss: () -> Unit) {
    var again by remember { mutableStateOf(0) }
    val found by produceState<Result<SongCredits?>?>(null, song.videoId, again) {
        value = null
        value = Credits.of(song)
    }
    PersonalSheet(song.title, song.artist, onDismiss) {
        val result = found
        val credits = result?.getOrNull()
        when {
            result == null -> {
                CircularProgressIndicator(color = coverAccent())
                Note(stringResource(R.string.personal_credits_looking))
            }
            result.isFailure -> {
                Note(stringResource(R.string.personal_credits_failed))
                BigButton(stringResource(R.string.retry), Modifier.fillMaxWidth()) { again++ }
            }
            credits == null -> Note(stringResource(R.string.personal_credits_none))
            else -> {
                if (credits.isCover) Note(stringResource(R.string.personal_credits_cover))
                if (credits.people.isNotEmpty()) {
                    Card(stringResource(R.string.personal_credits_people)) {
                        credits.people.forEach { (role, names) ->
                            LinkRow(names.joinToString(), Credits.heading(role), onClick = null)
                        }
                    }
                }
                Related(stringResource(R.string.personal_credits_samples), credits.samples, actions, onDismiss)
                Related(stringResource(R.string.personal_credits_sampled_by), credits.sampledBy, actions, onDismiss)
                Note(stringResource(R.string.personal_credits_source))
            }
        }
    }
}

@Composable
private fun Related(title: String, songs: List<RelatedSong>, actions: PersonalActions, onDismiss: () -> Unit) {
    if (songs.isEmpty()) return
    Card(title) {
        songs.forEach { other ->
            LinkRow(other.title, other.artist, SfIcons.MusicNote) {
                actions.search("${other.title} ${other.artist}")
                onDismiss()
            }
        }
    }
}

/** A song's page on song.link, which opens it in whichever music app the other person has. */
internal fun shareAnywhere(context: android.content.Context, song: Song) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://song.link/y/${song.videoId}")
    context.startActivity(Intent.createChooser(send, song.title))
}
