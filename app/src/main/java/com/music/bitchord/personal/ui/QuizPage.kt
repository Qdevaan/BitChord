package com.music.bitchord.personal.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.Quiz
import com.music.bitchord.personal.QuizQuestion
import com.music.bitchord.personal.SongPreview
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ten clips from the listener's own history, four names each: quicker is worth more. */
@Composable
internal fun QuizPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val clip by SongPreview.state.collectAsStateWithLifecycle()
    var questions by remember { mutableStateOf<List<QuizQuestion>?>(null) }
    var tooFew by remember { mutableStateOf(false) }
    var at by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Song?>(null) }
    var startedAt by remember { mutableLongStateOf(0L) }
    DisposableEffect(Unit) { onDispose { SongPreview.stop() } }

    fun ask(index: Int) {
        at = index
        picked = null
        startedAt = 0L
        questions?.getOrNull(index)?.let {
            SongPreview.play(context, it.answer, actions.player(), it.from, Quiz.CLIP_SECONDS)
        } ?: run {
            SongPreview.stop()
            if (score > prefs.quizBest) Personal.editPrefs { it.copy(quizBest = score) }
        }
    }

    fun begin() {
        scope.launch {
            val made = Quiz.make(ListeningStats.songHistory())
            tooFew = made == null
            questions = made ?: return@launch
            score = 0
            right = 0
            ask(0)
        }
    }

    // The clock runs from the first sound, so a slow line costs nothing.
    LaunchedEffect(clip) {
        if (clip?.stage == SongPreview.Stage.PLAYING && startedAt == 0L) startedAt = SystemClock.elapsedRealtime()
    }

    PersonalList(contentPadding) {
        val all = questions
        val question = all?.getOrNull(at)
        if (all == null) {
            item(key = "start") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Note(stringResource(if (tooFew) R.string.personal_quiz_too_few else R.string.personal_quiz_about))
                    if (prefs.quizBest > 0) Note(stringResource(R.string.personal_quiz_best, prefs.quizBest))
                    BigButton(stringResource(R.string.personal_quiz_start), Modifier.fillMaxWidth(), SfIcons.Play, onClick = ::begin)
                }
            }
            return@PersonalList
        }
        if (question == null) {
            item(key = "end") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        stringResource(R.string.personal_quiz_points, score),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Note(stringResource(R.string.personal_quiz_right, right, all.size))
                    Note(stringResource(R.string.personal_quiz_best, prefs.quizBest))
                    BigButton(stringResource(R.string.personal_quiz_again), Modifier.fillMaxWidth(), SfIcons.Play, onClick = ::begin)
                }
            }
            item(key = "songs") {
                Card(stringResource(R.string.personal_quiz_songs)) {
                    all.forEachIndexed { index, asked ->
                        ArtRow(asked.answer.thumbnailUrl, asked.answer.title, asked.answer.artist) {
                            actions.play(all.map { it.answer }, index, asked.answer.title)
                        }
                    }
                }
            }
            return@PersonalList
        }
        val failed = clip?.stage == SongPreview.Stage.FAILED && picked == null
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.personal_quiz_question, at + 1, all.size),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                LinearProgressIndicator(
                    progress = { at.toFloat() / all.size },
                    color = coverAccent(),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Note(
                    when {
                        failed -> stringResource(R.string.personal_quiz_failed)
                        clip?.stage == SongPreview.Stage.LOADING -> stringResource(R.string.personal_quiz_loading)
                        else -> stringResource(R.string.personal_quiz_points, score)
                    },
                )
            }
        }
        item(key = "choices") {
            Card {
                question.choices.forEach { choice ->
                    val isAnswer = choice.videoId == question.answer.videoId
                    LinkRow(
                        title = choice.title,
                        subtitle = choice.artist,
                        icon = when {
                            picked == null -> SfIcons.MusicNote
                            isAnswer -> SfIcons.Check
                            choice == picked -> SfIcons.Close
                            else -> SfIcons.MusicNote
                        },
                        danger = picked == choice && !isAnswer,
                        chevron = false,
                        onClick = {
                            // Before there is a sound there is nothing to have guessed.
                            if (picked == null && startedAt > 0L) {
                                picked = choice
                                score += Quiz.points(isAnswer, SystemClock.elapsedRealtime() - startedAt)
                                if (isAnswer) right++
                            }
                        }.takeIf { picked == null },
                    )
                }
            }
        }
        if (failed || picked != null) {
            item(key = "next") {
                BigButton(
                    stringResource(if (at + 1 == all.size) R.string.personal_quiz_result else R.string.personal_quiz_next),
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { ask(at + 1) }
            }
        }
    }
    // An answer given, on to the next by itself after a look at it.
    LaunchedEffect(picked) {
        if (picked != null) {
            delay(2_200)
            ask(at + 1)
        }
    }
}
