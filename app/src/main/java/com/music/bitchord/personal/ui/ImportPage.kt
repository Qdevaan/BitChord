package com.music.bitchord.personal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.personal.FileSong
import com.music.bitchord.personal.PlaylistFile
import com.music.bitchord.personal.PlaylistImport
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A playlist out of a file from another app, or out of a list typed or pasted. */
@Composable
internal fun ImportPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val untitled = stringResource(R.string.personal_import_untitled)
    var name by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var made by remember { mutableStateOf<LocalPlaylist?>(null) }
    var missing by remember { mutableStateOf<List<FileSong>>(emptyList()) }
    var unread by remember { mutableStateOf(false) }

    fun start(title: String, read: suspend () -> String) {
        job?.cancel()
        made = null
        missing = emptyList()
        unread = false
        job = scope.launch {
            try {
                val lines = withContext(Dispatchers.IO) { runCatching { PlaylistFile.read(read()) }.getOrDefault(emptyList()) }
                if (lines.isEmpty()) {
                    unread = true
                    return@launch
                }
                progress = 0 to lines.size
                val found = PlaylistImport.match(lines) { done -> progress = done to lines.size }
                missing = lines.filterIndexed { index, _ -> found[index] == null }
                val songs = found.filterNotNull().distinctBy { it.videoId }
                if (songs.isNotEmpty()) made = LocalPlaylistStore.savePlaylist(name.trim().ifEmpty { title }, songs)
            } catch (stopped: CancellationException) {
                throw stopped
            } finally {
                // Another may have been started in its place by now.
                if (job === coroutineContext[Job]) job = null
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val file = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
            start(file?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: untitled) {
                checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                    // No playlist runs to this; a film picked by mistake would.
                    val bytes = stream.readNBytesCompat(MOST_BYTES)
                    bytes.toString(Charsets.UTF_8)
                }
            }
        }
    }

    PersonalList(contentPadding) {
        item(key = "about") { Note(stringResource(R.string.personal_import_about)) }
        item(key = "name") { Field(name, stringResource(R.string.personal_import_name)) { name = it.take(100) } }
        item(key = "pick") {
            if (job == null) {
                BigButton(stringResource(R.string.personal_import_pick), Modifier.fillMaxWidth(), SfIcons.Folder) {
                    // Any type: hardly two phones agree on what an .m3u is.
                    pick.launch(arrayOf("*/*"))
                }
            } else {
                BigButton(stringResource(R.string.cancel), Modifier.fillMaxWidth(), quiet = true) { job?.cancel() }
            }
        }
        if (job != null && progress.second > 0) {
            item(key = "progress") {
                LinearProgressIndicator(
                    progress = { progress.first.toFloat() / progress.second },
                    color = coverAccent(),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Note(stringResource(R.string.personal_import_progress, progress.first, progress.second))
            }
        }
        if (unread) item(key = "unread") { Note(stringResource(R.string.personal_import_unread)) }
        made?.let { playlist ->
            item(key = "made") {
                Card {
                    ArtRow(playlist.songs.firstOrNull()?.thumbnailUrl, playlist.title, count(playlist.songs.size)) {
                        actions.openList(playlist.browseId, playlist.title)
                    }
                }
            }
        }
        if (missing.isNotEmpty()) {
            item(key = "missing") {
                Card(stringResource(R.string.personal_import_missing)) {
                    missing.take(200).forEach { line ->
                        val words = listOf(line.title, line.artist).filter { it.isNotBlank() }.joinToString(" ")
                        LinkRow(line.title.ifBlank { line.videoId.orEmpty() }, line.artist, SfIcons.MusicNote, onClick = { actions.search(words) }.takeIf { words.isNotBlank() })
                    }
                }
            }
        }
    }
}

private fun java.io.InputStream.readNBytesCompat(most: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        out.write(buffer, 0, read)
        check(out.size() <= most) { "Too large for a playlist" }
    }
    return out.toByteArray()
}

private const val MOST_BYTES = 4 * 1024 * 1024
