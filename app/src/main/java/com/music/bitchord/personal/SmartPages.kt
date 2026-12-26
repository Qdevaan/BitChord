package com.music.bitchord.personal

import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ListeningStats
import java.time.LocalDate
import java.time.LocalTime

/** The self-filling playlists as pages of the app. */
object SmartPages {
    suspend fun filled(): SmartPlaylists =
        SmartPlaylists(ListeningStats.songHistory(), Personal.book, LocalDate.now(), LocalTime.now().hour)

    suspend fun songs(browseId: String): List<Song> =
        filled().songsOf(browseId, PersonalStores.smart.value).orEmpty()

    fun title(browseId: String): String? {
        SmartPlaylists.listOf(browseId)?.let { return PersonalStores.app.getString(title(it)) }
        SmartPlaylists.ruleIdOf(browseId)?.let { id ->
            return PersonalStores.smart.value.rules.firstOrNull { it.id == id }?.name
        }
        return SmartPlaylists.tagOf(browseId)
    }

    fun title(list: SmartList): Int = when (list) {
        SmartList.REPEAT -> R.string.personal_smart_repeat
        SmartList.FAVOURITES -> R.string.personal_smart_favourites
        SmartList.TOP_RATED -> R.string.personal_smart_rated
        SmartList.FORGOTTEN -> R.string.personal_smart_forgotten
        SmartList.DISCOVERED -> R.string.personal_smart_discovered
        SmartList.NOW -> when (dayPart(LocalTime.now().hour)) {
            0 -> R.string.personal_smart_now_night
            1 -> R.string.personal_smart_now_morning
            2 -> R.string.personal_smart_now_afternoon
            else -> R.string.personal_smart_now_evening
        }
        SmartList.ON_THIS_DAY -> R.string.personal_smart_day
    }

    fun subtitle(list: SmartList): Int = when (list) {
        SmartList.REPEAT -> R.string.personal_smart_repeat_subtitle
        SmartList.FAVOURITES -> R.string.personal_smart_favourites_subtitle
        SmartList.TOP_RATED -> R.string.personal_smart_rated_subtitle
        SmartList.FORGOTTEN -> R.string.personal_smart_forgotten_subtitle
        SmartList.DISCOVERED -> R.string.personal_smart_discovered_subtitle
        SmartList.NOW -> R.string.personal_smart_now_subtitle
        SmartList.ON_THIS_DAY -> R.string.personal_smart_day_subtitle
    }
}
