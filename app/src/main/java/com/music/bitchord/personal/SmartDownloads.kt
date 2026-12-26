package com.music.bitchord.personal

import android.content.Context
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.download.Downloads
import kotlinx.serialization.Serializable

/** What the smart downloads have fetched themselves, so that only those are ever cleared again. */
@Serializable
data class SmartDownloadLog(val fetched: Set<String> = emptySet(), val checked: Long = 0L)

/** Keeps the songs played most on the phone, over Wi-Fi, and lets go of those that no longer are. */
object SmartDownloads {
    suspend fun run(context: Context, force: Boolean = false) {
        val store = PersonalStores.downloads
        val count = Personal.prefs.smartDownloads
        val now = System.currentTimeMillis()
        if (count == 0 && store.value.fetched.isEmpty()) return
        if (!force && now - store.value.checked < EVERY_MS) return
        // Only on a connection that costs nothing, whatever the download settings say.
        if (AppSettings.meteredConnection.value != false) return

        val gate = Personal.gate()
        val wanted = SmartPlaylists.most(ListeningStats.songHistory(), count)
            .filter { it.localUri == null && it.videoId.length == YOUTUBE_ID && gate.allows(it) }
        val ids = wanted.mapTo(HashSet()) { it.videoId }
        val saved = Downloads.saved.value
        store.value.fetched.filter { it !in ids && it in saved }.forEach { Downloads.delete(context, it) }
        val missing = wanted.filter { it.videoId !in saved }
        missing.forEach { Downloads.enqueue(context, it) }
        store.update { log -> SmartDownloadLog(log.fetched.intersect(ids) + missing.map { it.videoId }, now) }
    }

    private const val EVERY_MS = 20 * 3_600_000L
    private const val YOUTUBE_ID = 11
}
