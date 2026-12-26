package com.music.bitchord.personal

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import kotlinx.coroutines.flow.MutableStateFlow

/** What a shortcut or a pin on the home screen asks for. */
enum class ShortcutDoes { OPEN, PLAY, SHUFFLE, PAGE, SEARCH, VIDEOS, SITE }

data class ShortcutRequest(val does: ShortcutDoes, val id: String, val title: String)

/** The app icon's shortcuts, playlists pinned to the home screen, and the way back in from either. */
object Shortcuts {
    /** Asked for and not yet done; the app takes it once it is up. */
    val pending = MutableStateFlow<ShortcutRequest?>(null)

    fun consume(intent: Intent?): Boolean {
        if (intent?.action != ACTION) return false
        val does = ShortcutDoes.entries.firstOrNull { it.name == intent.getStringExtra(DOES) } ?: return false
        pending.value = ShortcutRequest(does, intent.getStringExtra(ID).orEmpty(), intent.getStringExtra(TITLE).orEmpty())
        // Read once: the same intent comes back when the screen is made anew.
        intent.action = Intent.ACTION_MAIN
        return true
    }

    private fun intent(context: Context, request: ShortcutRequest) = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .putExtra(DOES, request.does.name)
        .putExtra(ID, request.id)
        .putExtra(TITLE, request.title)

    /** The four on a long press of the app's icon. */
    fun publish(context: Context) {
        fun shortcut(key: String, label: Int, @DrawableRes icon: Int, does: ShortcutDoes, id: String = "") = ShortcutInfoCompat.Builder(context, key)
            .setShortLabel(context.getString(label))
            .setIcon(IconCompat.createWithResource(context, icon))
            .setIntent(intent(context, ShortcutRequest(does, id, context.getString(label))))
            .build()
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(
                    shortcut("search", R.string.search, R.drawable.ic_shortcut_search, ShortcutDoes.SEARCH),
                    shortcut(
                        "now", R.string.personal_shortcut_now, R.drawable.ic_shortcut_play, ShortcutDoes.SHUFFLE,
                        SmartPlaylists.browseId(SmartList.NOW),
                    ),
                    shortcut("mix", R.string.personal_mix, R.drawable.ic_shortcut_mix, ShortcutDoes.PAGE, "MIX"),
                    shortcut("downloads", R.string.downloads, R.drawable.ic_shortcut_download, ShortcutDoes.OPEN, PlaylistSongs.DOWNLOADS),
                ),
            )
        }
    }

    /** Asks the launcher to put a playlist on the home screen, under its own cover. */
    suspend fun pin(context: Context, request: ShortcutRequest, art: String?): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val cover = art?.let { cover(context, it) }
        val info = ShortcutInfoCompat.Builder(context, "pin:${request.does}:${request.id}")
            .setShortLabel(request.title.ifBlank { context.getString(R.string.app_name) })
            .setIcon(
                if (cover != null) IconCompat.createWithAdaptiveBitmap(cover) else IconCompat.createWithResource(context, R.mipmap.ic_launcher),
            )
            .setIntent(intent(context, request))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    /** The cover on a canvas half as large again, since a launcher cuts the edges off. */
    private suspend fun cover(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context).data(url).size(COVER).allowHardware(false).build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
        val square = Bitmap.createBitmap(COVER, COVER, Bitmap.Config.ARGB_8888)
        val source = image.toBitmap()
        val canvas = android.graphics.Canvas(square)
        val side = minOf(source.width, source.height)
        val from = android.graphics.Rect(
            (source.width - side) / 2, (source.height - side) / 2, (source.width + side) / 2, (source.height + side) / 2,
        )
        canvas.drawBitmap(source, from, android.graphics.Rect(0, 0, COVER, COVER), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        square
    }.getOrNull()

    private const val ACTION = "com.music.bitchord.personal.SHORTCUT"
    private const val DOES = "does"
    private const val ID = "id"
    private const val TITLE = "title"
    private const val COVER = 432
}
