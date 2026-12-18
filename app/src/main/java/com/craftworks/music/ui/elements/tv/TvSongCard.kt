package com.craftworks.music.ui.elements.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media.utils.MediaConstants.METADATA_KEY_IS_EXPLICIT
import androidx.media3.common.MediaItem
import androidx.media3.common.StarRating
import androidx.tv.material3.Card
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.WideCardContainer
import coil3.compose.SubcomposeAsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.craftworks.music.R
import com.craftworks.music.data.model.favorite
import com.craftworks.music.data.model.id

@Preview(showBackground = true, device = "id:tv_1080p")
@Composable
fun TvHorizontalSongCard(
    song: MediaItem = MediaItem.EMPTY,
    modifier: Modifier = Modifier,
    showTrackNumber: Boolean = false,
    onClick: () -> Unit = { },
    onLongClick: () -> Unit = { }
) {
    val context = LocalContext.current
    WideCardContainer(
        modifier = modifier,
        imageCard = {
            Card(
                onClick = onClick,
                onLongClick = onLongClick,
                interactionSource = it,
                content = {
                    if (showTrackNumber)
                        Box(
                            modifier = Modifier
                                .size(52.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = song.mediaMetadata.trackNumber.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                        }
                    else
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(song.mediaMetadata.artworkUri)
                                .diskCacheKey(song.mediaMetadata.id ?: song.mediaId)
                                .placeholderMemoryCacheKey(song.mediaMetadata.id ?: song.mediaId)
                                .memoryCacheKey(song.mediaMetadata.id ?: song.mediaId)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.FillHeight,
                            modifier = Modifier
                                .size(52.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                }
            )
        },
        title = {
            Row (
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = song.mediaMetadata.title.toString(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp)
                )
                if (song.mediaMetadata.extras?.getBoolean(METADATA_KEY_IS_EXPLICIT) == true)
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.rounded_explicit_24),
                        contentDescription = "Explicit",
                        tint = MaterialTheme.colorScheme.onBackground.copy(0.5f),
                        modifier = Modifier.size(16.dp)
                    )

                if (song.mediaMetadata.favorite == true) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.round_favorite_24),
                        contentDescription = stringResource(R.string.sort_by_favorite),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        subtitle = {
            Text(
                text = song.mediaMetadata.artist.toString(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp)
            )
        },
        description = {
            if (song.mediaMetadata.overallRating == null)
                return@WideCardContainer

            Row (
                modifier = Modifier.padding(start = 16.dp)
            ) {
                repeat((song.mediaMetadata.overallRating as StarRating).starRating.toInt()) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    )
}