package com.craftworks.music.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.craftworks.music.R
import com.craftworks.music.data.model.ProviderFeature
import com.craftworks.music.data.model.SongListSort
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.managers.MediaProviderManager
import com.craftworks.music.ui.elements.RippleEffect
import com.craftworks.music.ui.elements.SongsHorizontalColumn
import com.craftworks.music.ui.elements.TopBarWithSearch
import com.craftworks.music.ui.elements.dialogs.ErrorDialog
import com.craftworks.music.ui.playing.dpToPx
import com.craftworks.music.ui.viewmodels.SongsScreenViewModel

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Preview(showBackground = true, showSystemUi = true)
@Composable
fun SongsScreen(
    mediaController: MediaController? = null,
    viewModel: SongsScreenViewModel = hiltViewModel()
) {
    val allSongsList by viewModel.allSongs.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()

    val state = rememberPullToRefreshState()
    val isRefreshing by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    var showRipple by remember { mutableIntStateOf(0) }
    val rippleXOffset = LocalWindowInfo.current.containerSize.width / 2
    val rippleYOffset = dpToPx(12)

    val onRefresh: () -> Unit = {
        viewModel.getSongs()
        showRipple++
    }

    var showSortMenu by remember { mutableStateOf(false) }

    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()

    val showFavoritesOnly by viewModel.showFavoritesOnly.collectAsStateWithLifecycle()

    val currentProvider by MediaProviderManager.currentProvider.collectAsStateWithLifecycle()

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val sortTranslationBindings = mapOf(
        SongListSort.ALBUM to R.string.sort_by_album,
        SongListSort.ALBUM_ARTIST to R.string.sort_by_album_artist,
        SongListSort.ARTIST to R.string.sort_by_artist,
        SongListSort.BPM to R.string.sort_by_bpm,
        SongListSort.CHANNELS to R.string.sort_by_channels,
        SongListSort.COMMENT to R.string.sort_by_comment,
        SongListSort.DURATION to R.string.sort_by_duration,
        SongListSort.EXPLICIT_STATUS to R.string.sort_by_explicit_status,
        SongListSort.FAVORITE to R.string.sort_by_favorite,
        SongListSort.GENRE to R.string.sort_by_genre,
        SongListSort.ID to R.string.sort_by_id,
        SongListSort.NAME to R.string.sort_by_name,
        SongListSort.PLAY_COUNT to R.string.sort_by_play_count,
        SongListSort.RANDOM to R.string.sort_by_random,
        SongListSort.RATING to R.string.sort_by_rating,
        SongListSort.RECENTLY_ADDED to R.string.sort_by_recently_added,
        SongListSort.RECENTLY_PLAYED to R.string.sort_by_recently_played,
        SongListSort.RELEASE_DATE to R.string.sort_by_release_date,
        SongListSort.YEAR to R.string.sort_by_year,
    )

    PullToRefreshBox(
        state = state,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                TopBarWithSearch(
                    headerText = stringResource(R.string.nav_songs),
                    scrollBehavior = scrollBehavior,
                    onSearch = { query -> viewModel.search(query) },
                    searchResults = {
                        SongsHorizontalColumn(
                            songList = searchResults,
                            isSearch = true,
                            showFavoritesOnly = false,
                            viewModel = viewModel,
                            mediaController = mediaController
                        )
                    },
                    extraAction = {
                        Row {
                            if (currentProvider?.featureFlags?.contains(ProviderFeature.FAVORITES) ?: false) {
                                Box {
                                    IconButton(
                                        onClick = { viewModel.setShowFavoritesOnly(!showFavoritesOnly) }
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(if (showFavoritesOnly) androidx.media3.session.R.drawable.media3_icon_heart_filled else androidx.media3.session.R.drawable.media3_icon_heart_unfilled),
                                            contentDescription = stringResource(R.string.button_toggle_favorites),
                                        )
                                    }
                                }
                            }
                            if (currentProvider?.supportSongSortOrder ?: false) {
                                Box {
                                    IconButton(
                                        onClick = { viewModel.setOrder(sortOrder.invert()) }
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(if (sortOrder == SortOrder.ASC) R.drawable.arrow_upward_24px else R.drawable.arrow_downward_24px ),
                                            contentDescription = stringResource(R.string.button_toggle_sort_order),
                                        )
                                    }
                                }
                            }
                            if (currentProvider?.supportedSongSort.orEmpty().size > 1) {
                                Box {
                                    IconButton(
                                        onClick = { showSortMenu = true }
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.rounded_sort_24),
                                            contentDescription = stringResource(R.string.button_sort_by),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false }
                                    ) {
                                        currentProvider?.supportedSongSort.orEmpty().map {
                                            return@map DropdownMenuItem(
                                                text = {
                                                    Text(sortTranslationBindings[it]?.let { id ->
                                                        stringResource(
                                                            id
                                                        )
                                                    } ?: it.name)
                                                },
                                                onClick = {
                                                    viewModel.setSorting(it)
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                SongsHorizontalColumn(
                    songList = allSongsList,
                    isSearch = false,
                    showFavoritesOnly = showFavoritesOnly,
                    viewModel = viewModel,
                    mediaController = mediaController
                )
            }
        }
    }

    RippleEffect(
        center = Offset(rippleXOffset.toFloat(), rippleYOffset.toFloat()),
        color = MaterialTheme.colorScheme.surfaceVariant,
        key = showRipple
    )

    ErrorDialog(
        error = error,
    ) {
        viewModel.getSongs()
    }
}