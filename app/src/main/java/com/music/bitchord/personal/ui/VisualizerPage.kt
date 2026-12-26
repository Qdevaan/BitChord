package com.music.bitchord.personal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.music.bitchord.R
import com.music.bitchord.personal.PersonalSoundProcessor
import com.music.bitchord.personal.Spectrum
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class Look(val label: Int) {
    BARS(R.string.personal_look_bars),
    WAVE(R.string.personal_look_wave),
    RING(R.string.personal_look_ring),
}

/** The music, drawn. Listens in on the sound only while this page is up. */
@Composable
internal fun VisualizerPage(contentPadding: PaddingValues) {
    val spectrum = remember { Spectrum(BARS) }
    val shown = remember { FloatArray(BARS) }
    var frame by remember { mutableLongStateOf(0L) }
    var look by rememberSaveable { mutableStateOf(Look.BARS) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(spectrum) {
        PersonalSoundProcessor.tap = spectrum::write
        onDispose { PersonalSoundProcessor.tap = null }
    }
    LaunchedEffect(spectrum) {
        val heard = FloatArray(BARS)
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                val now = withFrameNanos { it }
                // Half the frames of a 120 Hz screen: smooth enough, at half the work.
                if (now - last < MIN_FRAME_NS) continue
                last = now
                spectrum.setRate(AudioOutputStatus.current.value.actualSampleRateHz ?: 0)
                withContext(Dispatchers.Default) { spectrum.read(heard, HEARD_LATER_MS) }
                for (i in shown.indices) {
                    // Up at once, down slowly, as a meter's needle falls.
                    shown[i] = if (heard[i] > shown[i]) shown[i] + (heard[i] - shown[i]) * 0.6f else shown[i] * 0.9f
                }
                frame = now
            }
        }
    }
    val accent = coverAccent()
    Box(Modifier.fillMaxSize().padding(contentPadding)) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 70.dp)) {
            // Read here, so each frame redraws and nothing else.
            if (frame < 0L) return@Canvas
            when (look) {
                Look.BARS -> bars(shown, accent)
                Look.WAVE -> wave(shown, accent)
                Look.RING -> ring(shown, accent)
            }
        }
        Pills(
            options = Look.entries,
            label = { stringResource(it.label) },
            selected = { it == look },
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) { look = it }
    }
}

private fun DrawScope.bars(levels: FloatArray, color: Color) {
    val gap = 3.dp.toPx()
    val width = (size.width - gap * (levels.size - 1)) / levels.size
    levels.forEachIndexed { index, level ->
        val height = (size.height * level).coerceAtLeast(width)
        drawRoundRect(
            color,
            topLeft = Offset(index * (width + gap), size.height - height),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2),
        )
    }
}

private fun DrawScope.wave(levels: FloatArray, color: Color) {
    val middle = size.height / 2
    for (side in intArrayOf(-1, 1)) {
        val path = Path().apply { moveTo(0f, middle) }
        val step = size.width / levels.size
        levels.forEachIndexed { index, level ->
            val x = index * step
            val y = middle + side * level * middle * 0.9f
            path.quadraticTo(x, y, x + step / 2, middle + side * ((level + (levels.getOrNull(index + 1) ?: 0f)) / 2) * middle * 0.9f)
        }
        path.lineTo(size.width, middle)
        path.close()
        drawPath(path, color.copy(alpha = if (side < 0) 1f else 0.45f))
    }
}

private fun DrawScope.ring(levels: FloatArray, color: Color) {
    val inner = size.minDimension * 0.24f
    val stroke = 5.dp.toPx()
    drawCircle(color.copy(alpha = 0.25f), inner - stroke * 2, center, style = Stroke(2.dp.toPx()))
    // Twice round, mirrored, so the low notes meet at the top.
    for (index in levels.indices) for (side in intArrayOf(-1, 1)) {
        val angle = -PI / 2 + side * PI * (index + 0.5) / levels.size
        val reach = inner + (size.minDimension / 2 - inner) * levels[index].coerceAtLeast(0.02f)
        val x = cos(angle).toFloat()
        val y = sin(angle).toFloat()
        drawLine(
            color,
            Offset(center.x + x * inner, center.y + y * inner),
            Offset(center.x + x * reach, center.y + y * reach),
            stroke,
            StrokeCap.Round,
        )
    }
}

private const val BARS = 40
private const val MIN_FRAME_NS = 14_000_000L

/** About what sits between this app's sound chain and the ear. */
private const val HEARD_LATER_MS = 250
