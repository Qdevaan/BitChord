package com.music.bitchord.personal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.music.bitchord.R
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.ui.navigation.AppRoute

/** The pages of the personal build. One route opens them all, so a new one is an entry here and a branch below. */
enum class PersonalPage(@StringRes val title: Int) {
    SONGS(R.string.personal_all_songs),
    LISTS(R.string.personal_lists),
    FOLDER(R.string.personal_folder),
    RELEASES(R.string.personal_releases),
    MIX(R.string.personal_mix),
    TASTE(R.string.personal_taste),
    GOALS(R.string.personal_goals),
    SOUND(R.string.personal_sound),
    CURVES(R.string.personal_curves),
    CURVE(R.string.personal_curve),
    VISUALIZER(R.string.personal_visualizer),
    ALARM(R.string.personal_alarm),
    RELAX(R.string.personal_relax),
    DRIVE(R.string.personal_drive),
    QUIZ(R.string.personal_quiz),
    SELECT(R.string.personal_select),
    IMPORT(R.string.personal_import),
    KEEP(R.string.personal_keep),
    VIDEOS(R.string.personal_video_page),
    /** A channel of YouTube or a playlist, by its id. */
    CHANNEL(R.string.personal_video_videos),
}

/** The playlists of the Library, for the pages that arrange them. */
class LibraryPlaylists(
    val items: List<ShelfItem>,
    val open: (ShelfItem) -> Unit,
    val menu: (ShelfItem) -> Unit,
)

/** What the page is called. Its list shows it as a heading, for the bar over it shows none. */
internal val LocalPageTitle = staticCompositionLocalOf<String?> { null }

@Composable
fun PersonalPageHost(
    page: PersonalPage,
    arg: String?,
    actions: PersonalActions,
    playlists: LibraryPlaylists,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
) = CompositionLocalProvider(LocalPageTitle provides personalPageTitle(AppRoute.Personal(page, arg))) {
    when (page) {
        PersonalPage.SONGS -> SongsPage(actions, contentPadding)
        PersonalPage.LISTS -> ListsPage(actions, contentPadding)
        PersonalPage.FOLDER -> FolderPage(arg.orEmpty(), playlists, onBack, contentPadding)
        PersonalPage.RELEASES -> ReleasesPage(actions, contentPadding)
        PersonalPage.MIX -> MixPage(actions, contentPadding)
        PersonalPage.TASTE -> TastePage(actions, contentPadding)
        PersonalPage.GOALS -> GoalsPage(contentPadding)
        PersonalPage.SOUND -> SoundPage(actions, contentPadding)
        PersonalPage.CURVES -> CurvesPage(actions, contentPadding)
        PersonalPage.CURVE -> CurvePage(arg.orEmpty(), onBack, contentPadding)
        PersonalPage.VISUALIZER -> VisualizerPage(contentPadding)
        PersonalPage.ALARM -> AlarmPage(playlists, contentPadding)
        PersonalPage.RELAX -> RelaxPage(contentPadding)
        PersonalPage.DRIVE -> DrivePage(actions, contentPadding)
        PersonalPage.QUIZ -> QuizPage(actions, contentPadding)
        PersonalPage.SELECT -> SelectPage(arg.orEmpty(), actions, contentPadding)
        PersonalPage.IMPORT -> ImportPage(actions, contentPadding)
        PersonalPage.KEEP -> KeepPage(actions, contentPadding)
        PersonalPage.VIDEOS -> VideosPage(actions, contentPadding)
        PersonalPage.CHANNEL -> ChannelPage(arg.orEmpty(), actions, contentPadding)
    }
}
