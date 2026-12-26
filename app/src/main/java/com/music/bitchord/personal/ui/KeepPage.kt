package com.music.bitchord.personal.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.Downloads
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.personal.SmartDownloads
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Smart downloads: how many of the songs played most are kept on the phone. */
@Composable
internal fun KeepPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val log by PersonalStores.downloads.state.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val downloads = stringResource(R.string.downloads)
    PersonalList(contentPadding) {
        item(key = "how") {
            Card {
                ValueSlider(
                    stringResource(R.string.personal_keep_songs), prefs.smartDownloads.toFloat(), 0f..200f,
                    if (prefs.smartDownloads == 0) stringResource(R.string.personal_off) else count(prefs.smartDownloads),
                ) { value -> Personal.editPrefs { it.copy(smartDownloads = (value / 10).roundToInt() * 10) } }
                LinkRow(
                    downloads, stringResource(R.string.personal_keep_here, log.fetched.count { it in saved }), SfIcons.Downloaded,
                ) { actions.openList(PlaylistSongs.DOWNLOADS, downloads) }
            }
        }
        item(key = "note") { Note(stringResource(R.string.personal_keep_note)) }
        if (prefs.smartDownloads > 0 || log.fetched.isNotEmpty()) {
            item(key = "now") {
                if (metered == false) {
                    BigButton(stringResource(R.string.personal_keep_now), Modifier.fillMaxWidth(), SfIcons.Download, quiet = true) {
                        scope.launch { SmartDownloads.run(context, force = true) }
                    }
                } else {
                    Note(stringResource(R.string.personal_keep_no_wifi))
                }
            }
        }
    }
}
