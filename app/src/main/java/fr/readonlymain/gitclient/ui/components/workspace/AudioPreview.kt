package fr.readonlymain.gitclient.ui.components.workspace

import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.FileVersion
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.NumberFormat

private const val BARS = 64

/** Each version of a sound, to be listened to one after the other. */
@Composable
internal fun AudioPreview(diff: FileDiff) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(8.dp)) {
        versionsOf(diff).forEach { (title, version) ->
            VersionTitle(title)
            AudioVersion(version)
        }
    }
}

private class Bytes(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val count = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }

    override fun getSize(): Long = bytes.size.toLong()
    override fun close() = Unit
}

private class SoundFacts(val sampleRate: Int?, val channels: Int?, val bits: Int?, val waveform: FloatArray?)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AudioVersion(version: FileVersion) {
    val bytes = version.bytes
    val player = remember(version) {
        bytes?.let {
            runCatching { MediaPlayer().apply { setDataSource(Bytes(it)); prepare() } }.getOrNull()
        }
    }
    val facts = remember(version) { bytes?.let { readWave(it) ?: readFormat(it) } }
    var playing by remember(player) { mutableStateOf(false) }
    var position by remember(player) { mutableIntStateOf(0) }
    DisposableEffect(player) {
        player?.setOnCompletionListener {
            playing = false
            position = it.duration
        }
        onDispose { player?.release() }
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = player?.currentPosition ?: 0
            delay(50)
        }
    }

    if (player == null) {
        Text(stringResource(R.string.preview_unavailable), Modifier.padding(8.dp))
    } else {
        val duration = player.duration.coerceAtLeast(1)
        val progress = (position.toFloat() / duration).coerceIn(0f, 1f)
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = spacedBy(16.dp)) {
                val waveform = facts?.waveform
                if (waveform == null) LinearWavyProgressIndicator({ progress }, Modifier.fillMaxWidth())
                else Waveform(waveform, progress)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(16.dp)) {
                    FilledIconButton(
                        onClick = {
                            if (playing) player.pause() else {
                                if (position >= duration) player.seekTo(0)
                                player.start()
                            }
                            playing = !playing
                        },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(
                            painterResource(
                                if (playing) R.drawable.ic_filled_pause else R.drawable.ic_filled_play_arrow
                            ),
                            stringResource(if (playing) R.string.pause else R.string.play)
                        )
                    }
                    Text(
                        stringResource(R.string.audio_position, time(position), time(duration)),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }
    }
    val numbers = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    Facts(
        listOfNotNull(
            player?.let {
                stringResource(R.string.audio_duration) to
                    stringResource(R.string.seconds, numbers.format(it.duration / 1000.0))
            },
            facts?.sampleRate?.let {
                stringResource(R.string.sample_rate) to stringResource(R.string.hertz, numbers.format(it))
            },
            facts?.channels?.let {
                stringResource(R.string.channels) to when (it) {
                    1 -> stringResource(R.string.mono)
                    2 -> stringResource(R.string.stereo)
                    else -> it.toString()
                }
            },
            facts?.bits?.let { stringResource(R.string.bit_depth) to stringResource(R.string.bits, it) },
            stringResource(R.string.file_size) to byteCount(version.size)
        )
    )
}

@Composable
private fun Waveform(peaks: FloatArray, progress: Float) {
    val played = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val step = size.width / peaks.size
        val width = step * 0.6f
        peaks.forEachIndexed { index, peak ->
            val height = (peak * size.height).coerceAtLeast(width)
            drawRoundRect(
                if (index < progress * peaks.size) played else rest,
                Offset(index * step, (size.height - height) / 2),
                Size(width, height),
                CornerRadius(width / 2)
            )
        }
    }
}

private fun time(milliseconds: Int): String =
    "%d:%04.1f".format(milliseconds / 60_000, milliseconds % 60_000 / 1000.0)

/** The format and the outline of an uncompressed 8 or 16-bit WAV file, or null for anything else. */
private fun readWave(bytes: ByteArray): SoundFacts? = runCatching {
    val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    fun tag(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
    if (bytes.size < 12 || tag(0) != "RIFF" || tag(8) != "WAVE") return null
    var at = 12
    var channels = 0
    var rate = 0
    var bits = 0
    var pcm = false
    while (at + 8 <= bytes.size) {
        val name = tag(at)
        val length = data.getInt(at + 4)
        val start = at + 8
        if (name == "fmt ") {
            pcm = data.getShort(start).toInt() == 1
            channels = data.getShort(start + 2).toInt()
            rate = data.getInt(start + 4)
            bits = data.getShort(start + 14).toInt()
        } else if (name == "data") {
            val size = minOf(length, bytes.size - start)
            val width = bits / 8
            val samples = if (width > 0) size / width else 0
            val peaks = if (!pcm || bits != 8 && bits != 16 || samples < BARS) null else FloatArray(BARS) { bar ->
                var peak = 0
                for (index in samples * bar.toLong() / BARS until samples * (bar + 1L) / BARS) {
                    val offset = start + index.toInt() * width
                    val value = if (bits == 16) data.getShort(offset).toInt() else ((bytes[offset].toInt() and 0xFF) - 128) shl 8
                    peak = maxOf(peak, kotlin.math.abs(value))
                }
                peak / 32768f
            }
            return SoundFacts(rate, channels, bits, peaks)
        }
        at = start + length + (length and 1)
        if (length < 0) break
    }
    null
}.getOrNull()

private fun readFormat(bytes: ByteArray): SoundFacts? = runCatching {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(Bytes(bytes))
        val format = extractor.getTrackFormat(0)
        fun number(key: String) = if (format.containsKey(key)) format.getInteger(key) else null
        SoundFacts(number(MediaFormat.KEY_SAMPLE_RATE), number(MediaFormat.KEY_CHANNEL_COUNT), null, null)
    } finally {
        extractor.release()
    }
}.getOrNull()
