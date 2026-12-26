package com.music.bitchord.ui.theme

import com.music.bitchord.ui.player.PlayerPlatform
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The app's accent: a colour out of the cover that is playing.
 *
 * Held apart from [MaterialTheme] on purpose. A new colour scheme recomposes
 * everything that reads any of its colours, which is every screen, on each
 * frame of the change; this one is read only by the few places that show it.
 */
object CoverAccent {
    var color: Color? by mutableStateOf(null)
        internal set
}

/** The accent to draw with: the playing cover's, or the theme's own while nothing plays. */
@Composable
@ReadOnlyComposable
fun coverAccent(): Color = CoverAccent.color ?: MaterialTheme.colorScheme.tertiary

/** Text and icons that sit on [accent]. */
fun onAccent(accent: Color): Color = if (accent.luminance() > 0.2f) Color(0xFF171412) else Color.White

/**
 * Keeps [CoverAccent] on [artworkUrl]'s colour. Call once, at the root, with
 * the song that is playing. The previous cover's colour stays until the new
 * one has been read, so a skip goes from one colour to the next.
 */
@Composable
fun FollowCoverAccent(artworkUrl: String?) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fallback = MaterialTheme.colorScheme.tertiary
    val reduceAnimation by PlayerPlatform.host.settings.reduceAnimation.collectAsStateWithLifecycle()
    val url = artworkUrl?.takeIf { it.isNotBlank() }
    val found = rememberArtworkAccent(url, dark)
    val held = remember(dark) { mutableStateOf<Color?>(null) }
    if (url == null) held.value = null else if (found != null) held.value = found
    val color by animateColorAsState(
        targetValue = held.value ?: fallback,
        animationSpec = if (reduceAnimation) snap() else tween(ACCENT_FADE_MS),
        label = "coverAccent",
    )
    SideEffect { CoverAccent.color = color }
}

private const val ACCENT_FADE_MS = 420
