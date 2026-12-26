package com.music.bitchord.personal

import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

/** Fetches AutoEq's list, once a month at most, and single corrections off it. Asked for by the headphone page only. */
object HeadphoneStore {
    @Volatile
    private var list: HeadphoneList? = null

    suspend fun list(): Result<HeadphoneList> = withContext(Dispatchers.IO) {
        list?.let { return@withContext Result.success(it) }
        runCatching {
            val file = File(PersonalStores.app.cacheDir, "autoeq-index.md")
            val kept = file.takeIf { it.exists() }
            val fresh = kept != null && System.currentTimeMillis() - kept.lastModified() < KEEP_MS
            val text = if (fresh) file.readText() else {
                // An old list still beats none when there is no connection.
                runCatching { get("INDEX.md").also(file::writeText) }.getOrElse { kept?.readText() ?: throw it }
            }
            HeadphoneList(text).also { if (it.all.isNotEmpty()) list = it }
        }
    }

    suspend fun curve(entry: Headphones): Result<SoundCurve> = withContext(Dispatchers.IO) {
        runCatching {
            SoundCurve.parse(entry.name, get(HeadphoneList.curvePath(entry))) ?: throw IOException("No filters for ${entry.path}")
        }
    }

    private fun get(path: String): String =
        Http.client.newCall(Request.Builder().url(BASE + path).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }

    private const val BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"
    private const val KEEP_MS = 30L * 86_400_000L
}
