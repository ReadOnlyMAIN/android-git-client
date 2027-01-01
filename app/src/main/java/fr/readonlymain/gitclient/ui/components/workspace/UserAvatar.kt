package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import coil3.network.HttpException
import coil3.request.CachePolicy
import coil3.request.ImageRequest

private const val HTTP_NOT_FOUND = 404

/** Provided at the root of the app, from the user's privacy setting. */
val LocalDownloadAvatars = compositionLocalOf { false }

@Composable
fun UserAvatar(
    email: String,
    name: String,
    modifier: Modifier = Modifier,
    small: Boolean = false
) {
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx() }
    val url = remember(email, sizePx) { avatarImageUrl(email, sizePx) }

    // Generate an avatar color based on username (unique but same for each commit).
    val backgroundColor = remember(name) {
        val hashName = name.hashCode()
        Color(
            red = (hashName and 0xFF0000 shr 16) / 255f,
            green = (hashName and 0x00FF00 shr 8) / 255f,
            blue = (hashName and 0x0000FF) / 255f,
            alpha = 1f
        )
    }
    // Whichever of black or white contrasts more with the generated colour (WCAG).
    val initialColor = if (backgroundColor.luminance() > 0.179f) Color.Black else Color.White

    Box(
        modifier = modifier
            .background(backgroundColor, CircleShape)
            .clip(CircleShape)
            .clearAndSetSemantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        // The initial stays visible until, or unless, the picture loads over it.
        Text(
            text = name.take(1).uppercase(),
            style = (if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge)
                .copy(fontWeight = FontWeight.Bold),
            color = initialColor,
            textAlign = TextAlign.Center
        )
        if (url !in MissingAvatars) {
            val context = LocalContext.current
            val download = LocalDownloadAvatars.current
            val request = remember(url, download) {
                ImageRequest.Builder(context)
                    .data(url)
                    // Pictures already saved are still shown when downloads are off.
                    .networkCachePolicy(if (download) CachePolicy.ENABLED else CachePolicy.DISABLED)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                onError = { error ->
                    // Other failures, such as being offline, are worth retrying later.
                    val cause = error.result.throwable
                    if (cause is HttpException && cause.response.code == HTTP_NOT_FOUND) {
                        MissingAvatars.add(url)
                    }
                }
            )
        }
    }
}
