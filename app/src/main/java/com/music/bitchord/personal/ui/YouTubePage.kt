package com.music.bitchord.personal.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.web.QuietWebChromeClient
import com.music.bitchord.personal.Clips
import com.music.bitchord.personal.SiteLook
import com.music.bitchord.personal.SongPreview
import com.music.bitchord.personal.YouTubeSite
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.delay

/**
 * YouTube's own page of a video, over the app, for one it plays nowhere else.
 *
 * [width] and [height] are the app's when it isn't [small]: in the small window
 * the page keeps its size and is shown from so near that only its video is seen.
 */
@Composable
internal fun YouTubePageHost(activity: Activity, small: Boolean, width: Dp, height: Dp, windowWidth: Dp) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) YouTubeSite.inFront = true
            if (event == Lifecycle.Event.ON_STOP) YouTubeSite.inFront = false
        }
        lifecycle.addObserver(watcher)
        onDispose {
            lifecycle.removeObserver(watcher)
            YouTubeSite.inFront = false
        }
    }
    val watching by YouTubeSite.open.collectAsStateWithLifecycle()
    val now = watching ?: return
    val page = remember { SitePage(activity) }
    DisposableEffect(lifecycle) {
        // YouTube's page plays while it is seen, and not after
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) page.rest()
            if (event == Lifecycle.Event.ON_START) page.wake()
        }
        lifecycle.addObserver(watcher)
        onDispose {
            lifecycle.removeObserver(watcher)
            page.destroy()
        }
    }
    LaunchedEffect(now) { page.open(now) }
    LaunchedEffect(page) {
        while (true) {
            delay(LOOK_MS)
            // Something else was started, from a link or the notification
            if (SongPreview.main?.isPlaying == true) YouTubeSite.close() else page.look()
        }
    }
    BackHandler(enabled = !small) { if (!page.back()) YouTubeSite.close() }

    var webTop by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
            // So that no tap falls through to the page of the app under this one
            .clickable(interactionSource = null, indication = null) {},
    ) {
        Column(
            if (small) {
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(width, height)
                    .graphicsLayer {
                        val video = page.seen?.takeIf { it.width > 0f } ?: return@graphicsLayer
                        val near = windowWidth.toPx() / video.width.dp.toPx()
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = near
                        scaleY = near
                        translationX = -video.left.dp.toPx() * near
                        translationY = -(webTop + video.top.dp.toPx()) * near
                    }
            } else {
                Modifier.fillMaxSize().statusBarsPadding()
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 4.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(56.dp).clip(CircleShape).clickable(onClick = YouTubeSite::close),
                ) {
                    Icon(SfIcons.Close, stringResource(R.string.close), tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(
                        now.song.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.personal_video_site),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AndroidView(
                factory = { page.web },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onPlaced { webTop = it.positionInParent().y }
                    .then(if (small) Modifier else Modifier.navigationBarsPadding()),
            )
        }
    }
}

/** The page itself, a window on youtube.com as any browser has. */
private class SitePage(private val activity: Activity) {
    /** Where the video is, as last looked at. */
    var seen by mutableStateOf<SiteLook?>(null)
        private set
    private var opened: YouTubeSite.Watching? = null
    private var looks = 0

    /** The video over the whole screen, and how to leave that. */
    private var whole: View? = null
    private var leaveWhole: (() -> Unit)? = null
    private var turned = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private val bars get() = WindowCompat.getInsetsController(activity.window, activity.window.decorView)

    @SuppressLint("SetJavaScriptEnabled")
    val web = WebView(activity).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(AndroidColor.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        // Tapping the video in the app was the wish to have it play
        settings.mediaPlaybackRequiresUserGesture = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val host = request.url.host.orEmpty()
                val page = request.url.scheme == "https" || request.url.scheme == "http"
                if (page && OWN.any { host == it || host.endsWith(".$it") }) return false
                // A link out of a description. What opens other apps is left alone.
                if (page && request.hasGesture()) leaveTo(request.url)
                return true
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                YouTubeSite.close()
                return true
            }
        }
        webChromeClient = object : QuietWebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) = showWhole(view, callback::onCustomViewHidden)
            override fun onHideCustomView() = hideWhole()
        }
    }

    fun open(watching: YouTubeSite.Watching) {
        opened = watching
        seen = null
        web.loadUrl(YouTubeSite.address(watching.song.videoId, watching.startMs))
    }

    fun look() {
        web.evaluateJavascript(SiteLook.QUESTION) { answer ->
            val look = SiteLook.of(answer)
            seen = look
            YouTubeSite.playing.value = look?.playing == true
            web.keepScreenOn = look?.playing == true
            val asked = opened
            if (look == null || asked == null || look.ad) return@evaluateJavascript
            // Another video may have been picked on the page
            val id = look.videoId ?: asked.song.videoId
            if (look.playing && ++looks % MARK_EVERY == 0 && Clips.has(id)) Clips.mark(id, look.ms, look.length)
            if (look.ended && id == asked.song.videoId && asked.next.isNotEmpty()) YouTubeSite.next()
        }
    }

    /** One step back on the page. False when there is none. */
    fun back(): Boolean {
        val leave = leaveWhole
        when {
            leave != null -> {
                leave()
                hideWhole()
            }
            web.canGoBack() -> web.goBack()
            else -> return false
        }
        return true
    }

    fun rest() {
        web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
        YouTubeSite.playing.value = false
        web.onPause()
    }

    fun wake() = web.onResume()

    fun destroy() {
        hideWhole()
        YouTubeSite.playing.value = false
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
    }

    private fun leaveTo(link: Uri) {
        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, link).addCategory(Intent.CATEGORY_BROWSABLE)) }
    }

    private fun showWhole(view: View, leave: () -> Unit) {
        hideWhole()
        whole = view
        leaveWhole = leave
        turned = activity.requestedOrientation
        view.setBackgroundColor(AndroidColor.BLACK)
        (activity.window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun hideWhole() {
        val view = whole ?: return
        whole = null
        leaveWhole = null
        (view.parent as? ViewGroup)?.removeView(view)
        activity.requestedOrientation = turned
        bars.show(WindowInsetsCompat.Type.systemBars())
    }

    private companion object {
        /** YouTube, and Google's page that asks about cookies or for an account. */
        val OWN = listOf("youtube.com", "youtu.be", "google.com")
        const val MARK_EVERY = 10
    }
}

private const val LOOK_MS = 1_000L
