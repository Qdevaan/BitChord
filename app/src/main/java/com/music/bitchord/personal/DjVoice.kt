package com.music.bitchord.personal

import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ListeningStats
import java.time.LocalTime
import java.util.Locale

/**
 * Says a line between songs, in the phone's own voice: what that was, what this
 * is, and now and then something about it. Nothing is sent anywhere to be spoken.
 */
object DjVoice {
    private var voice: TextToSpeech? = null
    private var ready = false
    private var songs = 0
    private var last: Song? = null

    /** A new song has begun. Called on the main thread. */
    fun onSong(song: Song) {
        val before = last
        if (before?.videoId == song.videoId) return
        last = song
        if (!Personal.prefs.djVoice) {
            quit()
            return
        }
        songs++
        // The first, and then every third: a companion, not a commentator.
        if (songs % EVERY != 1) return
        val line = line(song, before.takeIf { songs > 1 })
        if (voice == null) {
            voice = TextToSpeech(PersonalStores.app) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    voice?.run {
                        if (isLanguageAvailable(Locale.ENGLISH) >= TextToSpeech.LANG_AVAILABLE) language = Locale.ENGLISH
                        setAudioAttributes(
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                        )
                        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) = duck(true)
                            override fun onDone(id: String?) = duck(false)
                            override fun onStop(id: String?, interrupted: Boolean) = duck(false)

                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) = duck(false)
                        })
                    }
                    say(line)
                }
            }
        } else if (ready) {
            say(line)
        }
    }

    private fun say(line: String) {
        voice?.speak(line, TextToSpeech.QUEUE_FLUSH, Bundle(), "dj")
    }

    private fun duck(on: Boolean) {
        PersonalSoundProcessor.duck = if (on) DUCKED else 1f
    }

    private fun line(song: Song, before: Song?): String {
        val app = PersonalStores.app
        val title = spoken(song.title)
        val artist = ListeningStats.primaryArtist(song.artist) ?: song.artist
        val note = Personal.note(song.videoId)
        return when {
            before == null -> app.getString(
                when (LocalTime.now().hour) {
                    in 5..11 -> R.string.personal_dj_morning
                    in 12..17 -> R.string.personal_dj_afternoon
                    else -> R.string.personal_dj_evening
                },
                title, artist,
            )
            note?.rating == 5 -> app.getString(R.string.personal_dj_favourite, title, artist)
            leadArtistKey(before.artist) == leadArtistKey(song.artist) -> app.getString(R.string.personal_dj_more, artist, title)
            songs % 2 == 0 -> app.getString(R.string.personal_dj_was, spoken(before.title), title, artist)
            else -> app.getString(R.string.personal_dj_next, title, artist)
        }
    }

    /** A title the way it is said: without what is in brackets. */
    private fun spoken(title: String) = title.replace(Regex("""\s*[(\[].*?[)\]]"""), "").ifBlank { title }

    fun release() = quit()

    private fun quit() {
        songs = 0
        voice?.shutdown()
        voice = null
        ready = false
        duck(false)
    }

    private const val EVERY = 3
    private const val DUCKED = 0.25f
}
