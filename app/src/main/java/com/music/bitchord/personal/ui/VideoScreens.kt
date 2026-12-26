package com.music.bitchord.personal.ui

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.sources.AddonSource
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.personal.Clips
import com.music.bitchord.personal.ClipMark
import com.music.bitchord.personal.FollowedChannel
import com.music.bitchord.personal.Found
import com.music.bitchord.personal.NewVideos
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.Video
import com.music.bitchord.personal.VideoFilter
import com.music.bitchord.personal.VideoPages
import com.music.bitchord.personal.VideoRows
import com.music.bitchord.personal.VideoSearch
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.ui.SearchSource
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.NoArtwork
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.theme.coverAccent
import com.music.bitchord.ui.theme.onAccent
import kotlinx.coroutines.launch

private val PICTURE = RoundedCornerShape(12.dp)

/** What a channel or playlist is called, known before its page is in. */
internal val videoPageNames = mutableStateMapOf<String, String>()

/** Opens a channel's or a playlist's videos. */
private fun PersonalActions.openVideos(id: String, name: String) {
    videoPageNames[id] = name
    open(AppRoute.Personal(PersonalPage.CHANNEL, id))
}

/** The page of the channel [song] is from, if it is a clip: its maker is in no music catalogue. */
fun clipChannel(song: com.music.bitchord.data.model.Song?): AppRoute? {
    val id = song?.artistId?.takeIf { it.startsWith("UC") && Clips.has(song.videoId) } ?: return null
    videoPageNames[id] = song.artist
    return AppRoute.Personal(PersonalPage.CHANNEL, id)
}

/** Where the search looks. The addons are a choice only for who has some. */
@Composable
fun SearchSources(source: SearchSource, onChange: (SearchSource) -> Unit) {
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val addons = remember(configs) { SourceRegistry.active().any { it is AddonSource } }
    val choices = SearchSource.entries.filter { it != SearchSource.ADDONS || addons || source == it }
    PillSegmentedControl(
        options = choices.map {
            stringResource(
                when (it) {
                    SearchSource.YOUTUBE -> R.string.personal_search_music
                    SearchSource.VIDEOS -> R.string.search_source_youtube
                    SearchSource.LIBRARY -> R.string.library
                    SearchSource.ADDONS -> R.string.search_source_addons
                },
            )
        },
        selectedIndex = choices.indexOf(source),
        onSelect = { onChange(choices[it]) },
    )
}

/** The search of all YouTube, under the search field. */
@Composable
fun VideoSearchPage(
    query: String,
    actions: PersonalActions,
    onWords: (String) -> Unit,
    source: SearchSource,
    onSource: (SearchSource) -> Unit,
    topPadding: Dp,
    contentPadding: PaddingValues,
) {
    val found by VideoSearch.found.collectAsStateWithLifecycle()
    val filter by VideoSearch.filter.collectAsStateWithLifecycle()
    val book by PersonalStores.clips.state.collectAsStateWithLifecycle()
    val marks by PersonalStores.clipMarks.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().padding(top = topPadding)) {
        Box(Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 8.dp)) { SearchSources(source, onSource) }
        if (query.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PAGE_GUTTER)
                    .padding(bottom = 8.dp),
            ) {
                VideoFilter.entries.forEach { Pill(stringResource(it.title), it == filter) { VideoSearch.pick(it) } }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = PAGE_GUTTER,
                end = PAGE_GUTTER,
                top = 4.dp,
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val rows = found
            if (query.isBlank()) {
                val begun = Clips.unfinished(book, marks).take(CONTINUED)
                if (begun.isNotEmpty()) {
                    item(key = "begun") { Heading(stringResource(R.string.personal_video_continue)) }
                    items(begun, key = { "begun " + it.first.id }) { (video, mark) -> VideoRow(video, actions, mark) }
                }
                if (book.searches.isNotEmpty()) {
                    item(key = "searches") {
                        Card(stringResource(R.string.personal_video_searches)) {
                            book.searches.forEach { words ->
                                LinkRow(title = words, icon = SfIcons.History, chevron = false) {
                                    focus.clearFocus()
                                    onWords(words)
                                }
                            }
                            LinkRow(title = stringResource(R.string.personal_video_searches_clear), chevron = false, danger = true) {
                                PersonalStores.clips.update { it.copy(searches = emptyList()) }
                            }
                        }
                    }
                }
                if (begun.isEmpty() && book.searches.isEmpty()) {
                    item(key = "hint") { MessageState(stringResource(R.string.personal_video_hint_empty)) }
                }
            } else if (rows != null) {
                videoRows(rows, marks.marks, actions, VideoSearch::more, VideoSearch::again)
            }
        }
    }
}

/** The rows of [found], the way to more of them, and what to say when there are none. */
private fun LazyListScope.videoRows(
    found: VideoRows,
    marks: Map<String, ClipMark>,
    actions: PersonalActions,
    more: () -> Unit,
    again: () -> Unit,
) {
    items(found.rows, key = { "found " + it.key }) { row ->
        when (row) {
            is Found.Clip -> VideoRow(row.video, actions, marks[row.video.id])
            is Found.Channel -> ChannelRow(row.name, row.about, row.art) { actions.openVideos(row.id, row.name) }
            is Found.Playlist -> PictureRow(
                art = row.art,
                title = row.title,
                lines = listOf(row.by, stringResource(R.string.personal_video_list)),
                badge = row.count,
            ) { actions.openVideos(row.id, row.title) }
        }
    }
    when {
        found.failed -> item(key = "failed") {
            MessageState(
                stringResource(R.string.personal_video_failed),
                actionLabel = stringResource(R.string.personal_video_again),
                onAction = again,
            )
        }
        found.next != null || (found.loading && found.rows.isEmpty()) -> item(key = "more") {
            LaunchedEffect(found.next) { if (found.next != null) more() }
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = coverAccent())
            }
        }
        found.rows.isEmpty() -> item(key = "none") { MessageState(stringResource(R.string.personal_video_none)) }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = Modifier.padding(top = 4.dp),
)

@Composable
private fun VideoRow(video: Video, actions: PersonalActions, mark: ClipMark? = null, age: String? = video.age) = PictureRow(
    art = video.art,
    title = video.title,
    lines = listOf(video.channel, listOfNotNull(video.views, age).joinToString(" • ")),
    badge = if (video.live) stringResource(R.string.personal_video_live) else video.length,
    accent = video.live,
    part = mark?.takeIf { it.resume != null }?.part,
    onLongClick = { actions.songMenu(Clips.songs(listOf(video)).first()) },
) { actions.watchVideos(listOf(video)) }

private fun PersonalActions.watchVideos(videos: List<Video>, from: String = "YouTube") = watch(Clips.songs(videos), from)

/** A video or a list of them: its wide picture, with its length on it, and two lines on whose it is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PictureRow(
    art: String?,
    title: String,
    lines: List<String>,
    badge: String?,
    accent: Boolean = false,
    part: Float? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PICTURE)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Picture(art, badge, accent, part, Modifier.width(152.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            lines.filter { it.isNotBlank() }.forEach { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Picture(art: String?, badge: String?, accent: Boolean, part: Float?, modifier: Modifier) {
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(PICTURE)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        NoArtwork()
        AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (!badge.isNullOrBlank()) {
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = if (accent) onAccent(coverAccent()) else Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (accent) coverAccent() else Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (part != null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.5f)))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(part).height(4.dp).background(coverAccent()))
        }
    }
}

@Composable
private fun ChannelRow(name: String, about: String?, art: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(PICTURE).clickable(onClick = onClick),
    ) {
        Avatar(art, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!about.isNullOrBlank()) {
                Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Avatar(art: String?, size: Dp) = AsyncImage(
    model = art,
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
)

/** The rows of one channel or playlist, as far as they were asked for. */
private class OpenVideos(private val id: String) {
    var found by mutableStateOf(VideoRows(loading = true))
        private set

    suspend fun load() {
        found = VideoRows(loading = true)
        val page = VideoPages.of(id)
        found = if (page == null) VideoRows(failed = true) else VideoRows().plus(page)
        found.heading?.let { videoPageNames[id] = it.name }
    }

    suspend fun more() {
        val current = found
        val next = current.next ?: return
        val page = VideoPages.of(id, next)
        found = if (page == null) current.copy(next = null) else current.plus(page.of(current))
    }

    /** The pages after the first don't say whose they are. */
    private fun com.music.bitchord.personal.VideoPage.of(first: VideoRows): com.music.bitchord.personal.VideoPage {
        val channel = first.heading?.takeIf { it.id != null } ?: return this
        return copy(
            rows = rows.map { row ->
                if (row is Found.Clip && row.video.channel.isEmpty()) {
                    Found.Clip(row.video.copy(channel = channel.name, channelId = channel.id))
                } else {
                    row
                }
            },
        )
    }
}

/** A channel, with everything it has put up, or a playlist. */
@Composable
internal fun ChannelPage(id: String, actions: PersonalActions, contentPadding: PaddingValues) {
    val open = remember(id) { OpenVideos(id) }
    val scope = rememberCoroutineScope()
    val book by PersonalStores.clips.state.collectAsStateWithLifecycle()
    val marks by PersonalStores.clipMarks.state.collectAsStateWithLifecycle()
    LaunchedEffect(open) { open.load() }
    val found = open.found
    PersonalList(contentPadding) {
        val videos = found.rows.mapNotNull { (it as? Found.Clip)?.video }
        val heading = found.heading
        if (heading != null) {
            item(key = "heading") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (heading.id != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(heading.art, 64.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(heading.about.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (videos.isNotEmpty()) {
                            BigButton(stringResource(R.string.personal_video_play_all), Modifier.weight(1f), SfIcons.Play) {
                                actions.watchVideos(videos, heading.name)
                            }
                        }
                        if (heading.id != null) {
                            val follows = heading.id in book.channels
                            BigButton(
                                stringResource(if (follows) R.string.personal_video_following else R.string.personal_video_follow),
                                Modifier.weight(1f),
                                if (follows) SfIcons.Check else SfIcons.Add,
                                quiet = true,
                            ) {
                                val channel = FollowedChannel(heading.id, heading.name, heading.art, videos.take(15))
                                PersonalStores.clips.update { it.following(channel, !follows) }
                            }
                        }
                    }
                }
            }
        }
        videoRows(found, marks.marks, actions, { scope.launch { open.more() } }, { scope.launch { open.load() } })
    }
}

/** Everything about videos in one place: what was begun, what is new, and the channels followed. */
@Composable
internal fun VideosPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val book by PersonalStores.clips.state.collectAsStateWithLifecycle()
    val marks by PersonalStores.clipMarks.state.collectAsStateWithLifecycle()
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    LaunchedEffect(book.channels.keys) { NewVideos.refresh() }
    PersonalList(contentPadding) {
        item(key = "search") {
            Card {
                LinkRow(
                    title = stringResource(R.string.personal_video_find),
                    subtitle = stringResource(R.string.personal_video_find_subtitle),
                    icon = SfIcons.Video,
                ) { actions.searchVideos("") }
            }
        }
        val begun = Clips.unfinished(book, marks).take(CONTINUED)
        if (begun.isNotEmpty()) {
            item(key = "begun") { Heading(stringResource(R.string.personal_video_continue)) }
            items(begun, key = { "begun " + it.first.id }) { (video, mark) -> VideoRow(video, actions, mark) }
        }
        item(key = "channels") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(stringResource(R.string.personal_video_followed))
                if (book.channels.isEmpty()) {
                    Note(stringResource(R.string.personal_video_followed_none))
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(book.channels.values.sortedBy { it.name.lowercase() }, key = { it.id }) { channel ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(84.dp).clip(PICTURE).clickable { actions.openVideos(channel.id, channel.name) },
                            ) {
                                Avatar(channel.art, 68.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    channel.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        val newest = book.newest.take(NEWEST)
        if (newest.isNotEmpty()) {
            item(key = "newest") { Heading(stringResource(R.string.personal_video_new)) }
            items(newest, key = { "new " + it.id }) { VideoRow(it, actions, marks.marks[it.id], postedText(it)) }
        }
        item(key = "ways") {
            Card(stringResource(R.string.personal_video_ways)) {
                ToggleRow(
                    title = stringResource(R.string.personal_video_only_audio),
                    subtitle = stringResource(R.string.personal_video_only_audio_subtitle),
                    checked = prefs.videoAsAudio,
                    onChange = MusicOnlyPlayback::hidePicture,
                )
                ToggleRow(
                    title = stringResource(R.string.personal_video_float),
                    subtitle = stringResource(R.string.personal_video_float_subtitle),
                    checked = prefs.floatVideo,
                ) { on -> Personal.editPrefs { it.copy(floatVideo = on) } }
            }
        }
    }
}

/** "2 days ago" as of now, for a video looked up some time before. */
@Composable
private fun postedText(video: Video): String? = if (video.posted == 0L) {
    video.age
} else {
    remember(video.posted) {
        DateUtils.getRelativeTimeSpanString(video.posted, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }
}

/** The followed channels' newest videos, across the top of Discover. */
@Composable
fun NewVideosShelf(actions: PersonalActions) {
    val book by PersonalStores.clips.state.collectAsStateWithLifecycle()
    LaunchedEffect(book.channels.keys) { NewVideos.refresh() }
    val newest = remember(book.channels) { book.newest.take(SHELF) }
    if (newest.isEmpty()) return
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = PAGE_GUTTER)) {
            Text(
                stringResource(R.string.personal_video_new),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Pill(stringResource(R.string.personal_video_all), selected = false) { actions.open(AppRoute.Personal(PersonalPage.VIDEOS)) }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = PAGE_GUTTER), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(newest, key = { it.id }) { video ->
                Column(Modifier.width(220.dp).clip(PICTURE).clickable { actions.watchVideos(listOf(video)) }) {
                    Picture(video.art, video.length, accent = false, part = null, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        minLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(video.channel.takeIf { it.isNotBlank() }, postedText(video)).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private const val CONTINUED = 8
private const val NEWEST = 40
private const val SHELF = 12
