package com.music.bitchord.personal

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * One of the personal build's own records: a value in memory as a [StateFlow],
 * and one JSON file on disk that follows it.
 *
 * Read the first time it is asked for, and written off the main thread with
 * only the newest state ever waiting, so nothing here holds up a page.
 */
class PersonalStore<T : Any>(
    val name: String,
    private val serializer: KSerializer<T>,
    private val empty: T,
) {
    private val flow: MutableStateFlow<T> by lazy {
        MutableStateFlow(read()).also { state ->
            // Anything but what was just read, however soon it comes.
            val loaded = state.value
            PersonalStores.io.launch { state.filter { it !== loaded }.conflate().collect(::write) }
        }
    }

    val state: StateFlow<T> get() = flow.asStateFlow()
    val value: T get() = flow.value

    fun update(change: (T) -> T) = flow.update(change)

    /** What a backup holds of this record, or null while it is as the app came. */
    internal fun export(): String? =
        value.takeIf { it != empty }?.let { PersonalStores.json.encodeToString(serializer, it) }

    /** Takes a backup's copy; one that can't be read leaves the record as it is. */
    internal fun import(text: String?) {
        val read = if (text == null) empty else decode(text) ?: return
        flow.value = read
    }

    private fun decode(text: String): T? =
        runCatching { PersonalStores.json.decodeFromString(serializer, text) }
            .onFailure { Log.w(TAG, "Unreadable record $name", it) }
            .getOrNull()

    private fun read(): T {
        val file = PersonalStores.file(name)?.takeIf { it.exists() } ?: return empty
        return runCatching { file.readText() }.getOrNull()?.let(::decode) ?: empty
    }

    /** Written aside and swapped in, so a kill half way leaves the previous copy. */
    private fun write(value: T) {
        val file = PersonalStores.file(name) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val aside = File(file.path + ".tmp")
            aside.writeText(PersonalStores.json.encodeToString(serializer, value))
            if (!aside.renameTo(file)) {
                file.delete()
                aside.renameTo(file)
            }
        }.onFailure { Log.w(TAG, "Could not write record $name", it) }
    }

    private companion object {
        const val TAG = "BitChordPersonal"
    }
}

/** Every [PersonalStore], and where they live. */
object PersonalStores {
    internal val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @Volatile
    private var folder: File? = null

    lateinit var app: Context
        private set

    val songBook = PersonalStore("songbook", SongBook.serializer(), SongBook())
    val folders = PersonalStore("folders", PlaylistFolders.serializer(), PlaylistFolders())
    val smart = PersonalStore("smart", SmartRules.serializer(), SmartRules())
    val prefs = PersonalStore("prefs", PersonalPrefs.serializer(), PersonalPrefs())
    val releases = PersonalStore("releases", ReleaseShelf.serializer(), ReleaseShelf())

    val downloads = PersonalStore("downloads", SmartDownloadLog.serializer(), SmartDownloadLog())

    val clips = PersonalStore("clips", ClipBook.serializer(), ClipBook())
    val clipMarks = PersonalStore("clipmarks", ClipMarks.serializer(), ClipMarks())

    private val all = listOf(songBook, folders, smart, prefs, releases, downloads, clips, clipMarks)

    fun init(context: Context) {
        app = context.applicationContext
        folder = File(app.filesDir, "personal")
        // Read ahead of the first song or page that asks.
        io.launch { all.forEach { it.value } }
        PersonalSound.start(io)
    }

    internal fun file(name: String): File? = folder?.let { File(it, "$name.json") }

    fun exportAll(): Map<String, String> =
        all.mapNotNull { store -> store.export()?.let { store.name to it } }.toMap()

    /** A restore, so a record the backup doesn't mention goes back to empty. */
    fun importAll(records: Map<String, String>) {
        all.forEach { it.import(records[it.name]) }
    }
}
