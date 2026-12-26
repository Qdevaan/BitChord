package com.music.bitchord.personal.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SongPreview
import com.music.bitchord.personal.YouTubeSite
import com.music.bitchord.ui.player.AndroidMusicVideo
import com.music.bitchord.ui.player.MusicVideoEngine

/** A playing video in a small window over other apps: Android's picture in picture. */
object FloatingVideo {
    /** Whether the whole app is that small window now. */
    var inside by mutableStateOf(false)
        private set

    fun supported(activity: Activity): Boolean =
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /** To be called once, as [activity] is made. */
    fun follow(activity: ComponentActivity) {
        inside = false
        activity.addOnPictureInPictureModeChangedListener { inside = it.isInPictureInPictureMode }
    }

    fun enter(activity: Activity) {
        // Switched off for the app in Android's settings, it is an error to ask.
        runCatching { activity.enterPictureInPictureMode(params(if (YouTubeSite.open.value != null) WIDE else MusicVideoEngine.aspect.value).build()) }
    }

    /** The app is being left. From Android 12 on the window opens by itself, see [arm]. */
    fun left(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || !supported(activity)) return
        val shown = YouTubeSite.playing.value || (MusicVideoEngine.playing.value && MusicVideoEngine.shownVideoId.value != null)
        if (Personal.prefs.floatVideo && shown) enter(activity)
    }

    internal fun arm(activity: Activity, ready: Boolean, aspect: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !supported(activity)) return
        runCatching { activity.setPictureInPictureParams(params(aspect).setAutoEnterEnabled(ready).build()) }
    }

    /** YouTube's page shows every video in a frame of this shape. */
    internal const val WIDE = 16f / 9f

    private fun params(aspect: Float): PictureInPictureParams.Builder =
        // Android refuses a shape narrower or wider than these.
        PictureInPictureParams.Builder().setAspectRatio(Rational((aspect.coerceIn(0.45f, 2.35f) * 1000).toInt(), 1000))
}

/**
 * The app, and over it the video alone while the app is a small window.
 *
 * The app stays laid out at the [width] and [height] it had: it comes back as
 * it was left, and no page has to fit a window the size of a stamp.
 */
@Composable
fun WithFloatingVideo(activity: Activity, width: Dp, height: Dp, app: @Composable (width: Dp, height: Dp) -> Unit) {
    val small = FloatingVideo.inside || activity.isInPictureInPictureMode
    val held = remember { arrayOf(DpSize(width, height)) }
    if (!small) held[0] = DpSize(width, height)
    val size = held[0]
    Box(if (small) Modifier.requiredSize(size.width, size.height) else Modifier.fillMaxSize()) { app(size.width, size.height) }

    val shown by MusicVideoEngine.shownVideoId.collectAsStateWithLifecycle()
    val playing by MusicVideoEngine.playing.collectAsStateWithLifecycle()
    val aspect by MusicVideoEngine.aspect.collectAsStateWithLifecycle()
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val site by YouTubeSite.open.collectAsStateWithLifecycle()
    val sitePlays by YouTubeSite.playing.collectAsStateWithLifecycle()
    val ready = prefs.floatVideo && if (site != null) sitePlays else playing && shown != null
    val shape = if (site != null) FloatingVideo.WIDE else aspect
    LaunchedEffect(ready, shape) { FloatingVideo.arm(activity, ready, shape) }
    YouTubePageHost(activity, small, size.width, size.height, windowWidth = width)

    if (!small || site != null) return
    var video by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) { shown?.let { video = it } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = remember(shown) { SongPreview.main?.mediaMetadata?.artworkUri },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        AndroidMusicVideo(video.orEmpty(), fit = true, onRenderedChanged = {}, modifier = Modifier.fillMaxSize(), priority = 9)
    }
}
