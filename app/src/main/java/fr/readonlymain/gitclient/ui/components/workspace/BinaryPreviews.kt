package fr.readonlymain.gitclient.ui.components.workspace

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.FileVersion
import java.text.NumberFormat

private const val MAX_IMAGE_SIDE = 2048
/** Images this small are usually pixel art, which smoothing would blur. */
private const val PIXEL_ART_SIDE = 256

@Composable
internal fun byteCount(size: Long): String =
    stringResource(R.string.byte_count, NumberFormat.getIntegerInstance().format(size))

/** The titles of the two versions, when there are two. */
@Composable
internal fun versionsOf(diff: FileDiff): List<Pair<String?, FileVersion>> {
    val before = diff.before
    val after = diff.after
    return if (before != null && after != null) {
        listOf(stringResource(R.string.version_before) to before, stringResource(R.string.version_after) to after)
    } else {
        listOfNotNull(before, after).map { null to it }
    }
}

@Composable
internal fun VersionTitle(title: String?) {
    if (title != null) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/** Both versions of an image, side by side where there is room. */
@Composable
internal fun ImagePreview(diff: FileDiff) {
    val versions = versionsOf(diff)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > 560.dp) {
            Row(horizontalArrangement = spacedBy(8.dp)) {
                versions.forEach { (title, version) -> ImageVersion(title, version, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = spacedBy(8.dp)) {
                versions.forEach { (title, version) -> ImageVersion(title, version, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun ImageVersion(title: String?, version: FileVersion, modifier: Modifier) {
    val image = remember(version) { version.bytes?.let(::decode) }
    Column(modifier.fillMaxSize(), verticalArrangement = spacedBy(4.dp)) {
        VersionTitle(title)
        val dark = MaterialTheme.colorScheme.surfaceContainerHighest
        val light = MaterialTheme.colorScheme.surfaceContainerLow
        Surface(Modifier.weight(1f).fillMaxWidth(), shape = MaterialTheme.shapes.large, color = light) {
            if (image == null) {
                Column(verticalArrangement = spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.preview_unavailable))
                }
            } else {
                Image(
                    image.bitmap,
                    contentDescription = title ?: stringResource(R.string.image_preview),
                    contentScale = ContentScale.Fit,
                    filterQuality = if (maxOf(image.width, image.height) <= PIXEL_ART_SIDE) FilterQuality.None
                    else FilterQuality.Medium,
                    // A checkerboard shows which parts are transparent.
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val cell = 12.dp.toPx()
                            var row = 0
                            while (row * cell < size.height) {
                                var column = row % 2
                                while (column * cell < size.width) {
                                    drawRect(dark, Offset(column * cell, row * cell), Size(cell, cell))
                                    column += 2
                                }
                                row++
                            }
                        }
                        .padding(24.dp)
                )
            }
        }
        val size = byteCount(version.size)
        Text(
            if (image == null) size else stringResource(R.string.image_info, image.width, image.height, size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

private class Decoded(val bitmap: androidx.compose.ui.graphics.ImageBitmap, val width: Int, val height: Int)

private fun decode(bytes: ByteArray): Decoded? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    return Decoded(bitmap.asImageBitmap(), bounds.outWidth, bounds.outHeight)
}

/** Names and values, one pair per line. */
@Composable
internal fun Facts(facts: List<Pair<String, String>>) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = spacedBy(12.dp)) {
            facts.forEach { (name, value) ->
                Row(horizontalArrangement = spacedBy(16.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        value,
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** A file without a text or media preview: what it is and how its size changed. */
@Composable
internal fun BinaryPreview(path: String, diff: FileDiff, change: FileChange?) {
    val extension = path.substringAfterLast('.', "").lowercase()
    val type = when {
        extension in setOf("res", "tres", "scn") -> stringResource(R.string.godot_resource, extension)
        extension.isEmpty() -> stringResource(R.string.binary_file)
        else -> stringResource(R.string.file_of_type, extension.uppercase(), extension)
    }
    val large = listOfNotNull(diff.before, diff.after).any { it.size > 1_000_000 }
    Column(Modifier.fillMaxSize(), verticalArrangement = spacedBy(8.dp)) {
        Surface(
            Modifier.weight(1f).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    painterResource(fileIcon(path)),
                    contentDescription = null,
                    tint = change?.iconColor() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(96.dp)
                )
                Text(
                    stringResource(if (large) R.string.large_file else R.string.binary_file),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    stringResource(R.string.no_text_preview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val before = diff.before?.let { stringResource(R.string.size_before) to byteCount(it.size) }
        val after = diff.after?.let { stringResource(R.string.size_after) to byteCount(it.size) }
        Facts(listOfNotNull(stringResource(R.string.file_type) to type, before, after))
    }
}
